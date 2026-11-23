package net.onewaycraft.oneWayClan;

import net.onewaycraft.oneWayClan.cache.ClanCache;
import net.onewaycraft.oneWayClan.cache.InviteCache;
import net.onewaycraft.oneWayClan.cache.PlayerIndex;
import net.onewaycraft.oneWayClan.command.BannerCommandExecutor;
import net.onewaycraft.oneWayClan.command.ClanChatShortcutExecutor;
import net.onewaycraft.oneWayClan.command.ClanCommandExecutor;
import net.onewaycraft.oneWayClan.command.ClanTabCompleter;
import net.onewaycraft.oneWayClan.command.sub.BaseCommand;
import net.onewaycraft.oneWayClan.command.sub.ChatCommand;
import net.onewaycraft.oneWayClan.command.sub.PromoteCommand;
import net.onewaycraft.oneWayClan.integration.ChatControlHook;
import net.onewaycraft.oneWayClan.integration.PlaceholderAPIHook;
import net.onewaycraft.oneWayClan.listener.*;
import net.onewaycraft.oneWayClan.service.*;
import net.onewaycraft.oneWayClan.storage.ClanRepository;
import net.onewaycraft.oneWayClan.storage.ConfigManager;
import net.onewaycraft.oneWayClan.storage.DatabaseManager;
import net.onewaycraft.oneWayClan.storage.MessageManager;
import net.onewaycraft.oneWayClan.util.PermissionUtil;
import net.onewaycraft.oneWayClan.util.SchedulerUtil;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.UUID;

public final class OneWayClan extends JavaPlugin {

    private ConfigManager configManager;
    private MessageManager messageManager;
    private DatabaseManager databaseManager;
    private ClanCache clanCache;
    private PlayerIndex playerIndex;
    private InviteCache inviteCache;
    private ClanRepository clanRepository;

    private ClanService clanService;
    private InviteService inviteService;
    private AllianceService allianceService;
    private BaseService baseService;
    private StatsService statsService;
    private PvpService pvpService;

    /**
     * Guards every check-then-act change to clan membership, roles, alliances and bases.
     * On Paper all commands already run on the main thread, so this lock is never
     * contended. On Folia commands run on each player's region thread in parallel, and
     * without it two players could, for example, both join a clan that has one slot
     * left, or the same player could end up in two clans.
     */
    private final Object clanLock = new Object();

    @Override
    public void onEnable() {
        // 1. Save default configs
        saveDefaultConfig();

        // 2. Initialize managers
        configManager = new ConfigManager(this);
        messageManager = new MessageManager(this);

        // 2.1 Initialize PermissionUtil with configurable permissions
        PermissionUtil.init(configManager);

        // 3. Initialize caches
        clanCache = new ClanCache();
        playerIndex = new PlayerIndex();
        inviteCache = new InviteCache(configManager.getInviteExpirationSeconds() * 1000L);

        // 4. Initialize database and repository, then load data into the caches.
        //    If any of this fails, running with an empty cache would make every later
        //    save collide with the existing rows, so the plugin disables itself instead.
        try {
            databaseManager = new DatabaseManager(this, configManager);
        } catch (RuntimeException e) {
            getLogger().severe("Could not connect to the database: " + e.getMessage());
            disableSelf();
            return;
        }
        if (!databaseManager.createTables()) {
            disableSelf();
            return;
        }
        clanRepository = new ClanRepository(this, databaseManager);
        if (!clanRepository.loadAll(clanCache, playerIndex)) {
            disableSelf();
            return;
        }

        // 5.1 Register ChatControl party EARLY (before ChatControl loads its channels)
        ChatControlHook.registerParty(this);

        // 6. Initialize services
        clanService = new ClanService(clanCache, playerIndex, clanRepository, configManager, messageManager, this);
        inviteService = new InviteService(inviteCache, clanCache, playerIndex, clanRepository, configManager, messageManager, this);
        allianceService = new AllianceService(clanCache, clanRepository, messageManager, this);
        baseService = new BaseService(clanCache);
        statsService = new StatsService(clanCache, playerIndex, clanRepository, this);
        pvpService = new PvpService(clanCache, playerIndex, clanRepository, messageManager, this);

        // 7. Register commands
        ClanCommandExecutor clanExecutor = new ClanCommandExecutor(this);
        getCommand("cla").setExecutor(clanExecutor);
        getCommand("cla").setTabCompleter(new ClanTabCompleter(clanExecutor));
        getCommand("bandeira").setExecutor(new BannerCommandExecutor(this));
        getCommand("cc").setExecutor(new ClanChatShortcutExecutor(this));

        // 8. Register listeners
        getServer().getPluginManager().registerEvents(new ChatListener(this), this);
        getServer().getPluginManager().registerEvents(new PvpListener(this), this);
        getServer().getPluginManager().registerEvents(new BannerBreakListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerDeathListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerJoinQuitListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerMoveListener(this), this);

        // 9. PlaceholderAPI integration (soft dependency)
        PlaceholderAPIHook.register(this);

        // 9.1 ChatControl event listeners (delayed 1 tick — ChatControl loads after us due to loadbefore)
        ChatControlHook.registerListenersDelayed(this);

        // 10. Schedule periodic auto-save (queued on the repository's writer thread)
        long autoSaveTicks = Math.max(20L, configManager.getAutoSaveIntervalTicks());
        SchedulerUtil.runAsyncTimer(this, () -> clanRepository.saveAllDirtyAsync(clanCache),
                autoSaveTicks, autoSaveTicks);

        // 11. Schedule invite expiration cleanup
        SchedulerUtil.runAsyncTimer(this, inviteCache::purgeExpired, 600L, 600L);

        getLogger().info("OneWayClan enabled successfully!");
    }

    private void disableSelf() {
        getLogger().severe("Disabling OneWayClan: the database is not usable. Check the database settings in config.yml.");
        if (databaseManager != null) {
            databaseManager.shutdown();
            databaseManager = null;
        }
        clanRepository = null;
        getServer().getPluginManager().disablePlugin(this);
    }

    @Override
    public void onDisable() {
        // Let queued async writes finish (in order), then save everything synchronously
        if (clanRepository != null && clanCache != null) {
            clanRepository.shutdownWriter();
            clanRepository.saveAll(clanCache);
        }

        // Shutdown database pool
        if (databaseManager != null) {
            databaseManager.shutdown();
        }

        getLogger().info("OneWayClan disabled.");
    }

    /**
     * Clears per-player transient state: clan chat toggle, ChatControl channel snapshot,
     * pending base teleport and pending leadership transfer. Called when the player quits
     * and when they stop being a member (kick, leave, disband).
     */
    public void clearPlayerState(UUID playerUuid) {
        ChatCommand.removeToggle(playerUuid);
        ChatControlHook.clearWriteChannelSnapshot(playerUuid);
        BaseCommand.cancelTeleport(playerUuid);
        PromoteCommand.removePending(playerUuid);
    }

    // --- Getters ---

    public ConfigManager getConfigManager() { return configManager; }
    public MessageManager getMessageManager() { return messageManager; }
    public ClanCache getClanCache() { return clanCache; }
    public PlayerIndex getPlayerIndex() { return playerIndex; }
    public InviteCache getInviteCache() { return inviteCache; }
    public ClanRepository getClanRepository() { return clanRepository; }
    public ClanService getClanService() { return clanService; }
    public InviteService getInviteService() { return inviteService; }
    public AllianceService getAllianceService() { return allianceService; }
    public BaseService getBaseService() { return baseService; }
    public StatsService getStatsService() { return statsService; }
    public PvpService getPvpService() { return pvpService; }
    public Object getClanLock() { return clanLock; }
}
