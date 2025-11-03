package net.onewaycraft.oneWayClan;

import net.onewaycraft.oneWayClan.cache.ClanCache;
import net.onewaycraft.oneWayClan.cache.InviteCache;
import net.onewaycraft.oneWayClan.cache.PlayerIndex;
import net.onewaycraft.oneWayClan.command.BannerCommandExecutor;
import net.onewaycraft.oneWayClan.command.ClanChatShortcutExecutor;
import net.onewaycraft.oneWayClan.command.ClanCommandExecutor;
import net.onewaycraft.oneWayClan.command.ClanTabCompleter;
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
import java.util.concurrent.ConcurrentHashMap;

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

    private final ConcurrentHashMap<UUID, Boolean> chatToggles = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        // 1. Save default configs
        saveDefaultConfig();
        saveResource("lang.yml", false);

        // 2. Initialize managers
        configManager = new ConfigManager(this);
        messageManager = new MessageManager(this);

        // 2.1 Initialize PermissionUtil with configurable permissions
        PermissionUtil.init(configManager);

        // 3. Initialize caches
        clanCache = new ClanCache();
        playerIndex = new PlayerIndex();
        inviteCache = new InviteCache(configManager.getInviteExpirationSeconds() * 1000L);

        // 4. Initialize database and repository
        databaseManager = new DatabaseManager(this, configManager);
        databaseManager.createTables();
        clanRepository = new ClanRepository(this, databaseManager);

        // 5. Load data from database into caches
        clanRepository.loadAll(clanCache, playerIndex);

        // 5.1 Register ChatControl party EARLY (before ChatControl loads its channels)
        ChatControlHook.registerParty(this);

        // 6. Initialize services
        clanService = new ClanService(clanCache, playerIndex, clanRepository, configManager, messageManager, this);
        inviteService = new InviteService(inviteCache, clanCache, playerIndex, clanRepository, configManager, messageManager, this);
        allianceService = new AllianceService(clanCache, clanRepository, messageManager, this);
        baseService = new BaseService(clanCache, clanRepository, configManager, messageManager, this);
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

        // 10. Schedule periodic auto-save
        long autoSaveTicks = configManager.getAutoSaveIntervalTicks();
        SchedulerUtil.runGlobalTimer(this, () ->
            SchedulerUtil.runAsync(this, () -> clanRepository.saveAllDirty(clanCache)),
            autoSaveTicks, autoSaveTicks
        );

        // 11. Schedule invite expiration cleanup
        SchedulerUtil.runAsyncTimer(this, inviteCache::purgeExpired, 600L, 600L);

        getLogger().info("OneWayClan enabled successfully!");
    }

    @Override
    public void onDisable() {
        // Save all data synchronously on shutdown
        if (clanRepository != null && clanCache != null) {
            clanRepository.saveAll(clanCache);
        }

        // Shutdown database pool
        if (databaseManager != null) {
            databaseManager.shutdown();
        }

        getLogger().info("OneWayClan disabled.");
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
    public ConcurrentHashMap<UUID, Boolean> getChatToggles() { return chatToggles; }
}
