package net.onewaycraft.oneWayClan.service;

import net.onewaycraft.oneWayClan.cache.ClanCache;
import net.onewaycraft.oneWayClan.model.Clan;
import net.onewaycraft.oneWayClan.model.ClanBase;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.util.NumberConversions;

import java.util.Optional;

/**
 * Lookups for clan bases. Setting and teleporting to a base live in BaseCommand.
 */
public class BaseService {

    private final ClanCache clanCache;

    public BaseService(ClanCache clanCache) {
        this.clanCache = clanCache;
    }

    /**
     * Returns the clan whose base banner sits at this block position, if any.
     */
    public Optional<Clan> hasBannerAt(Location location) {
        if (location == null || location.getWorld() == null) {
            return Optional.empty();
        }

        String worldName = location.getWorld().getName();
        int blockX = location.getBlockX();
        int blockY = location.getBlockY();
        int blockZ = location.getBlockZ();

        for (Clan clan : clanCache.getAll()) {
            ClanBase base = clan.getBase();
            if (base == null) continue;

            // floor, not (int): (int) -120.4 is -120 but the block is -121
            if (base.getWorldName().equals(worldName)
                    && NumberConversions.floor(base.getX()) == blockX
                    && NumberConversions.floor(base.getY()) == blockY
                    && NumberConversions.floor(base.getZ()) == blockZ) {
                return Optional.of(clan);
            }
        }

        return Optional.empty();
    }

    /**
     * Returns the clan whose base banner stands on top of this block, if any.
     * Breaking that block would pop the banner without going through the raid logic.
     */
    public Optional<Clan> baseAbove(Block block) {
        return hasBannerAt(block.getRelative(BlockFace.UP).getLocation());
    }
}
