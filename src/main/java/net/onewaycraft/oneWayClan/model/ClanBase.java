package net.onewaycraft.oneWayClan.model;

import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;

import java.util.List;
import java.util.Map;

public class ClanBase {

    private final String worldName;
    private final double x;
    private final double y;
    private final double z;
    private final float yaw;
    private final float pitch;
    private final String bannerBaseColor;
    private final List<Map<String, String>> bannerPatterns;

    public ClanBase(String worldName, double x, double y, double z, float yaw, float pitch,
                    String bannerBaseColor, List<Map<String, String>> bannerPatterns) {
        this.worldName = worldName;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.bannerBaseColor = bannerBaseColor;
        this.bannerPatterns = bannerPatterns;
    }

    public String getWorldName() { return worldName; }
    public double getX() { return x; }
    public double getY() { return y; }
    public double getZ() { return z; }
    public float getYaw() { return yaw; }
    public float getPitch() { return pitch; }
    public String getBannerBaseColor() { return bannerBaseColor; }
    public List<Map<String, String>> getBannerPatterns() { return bannerPatterns; }

    public Location toLocation(Server server) {
        World world = server.getWorld(worldName);
        if (world == null) return null;
        return new Location(world, x, y, z, yaw, pitch);
    }
}
