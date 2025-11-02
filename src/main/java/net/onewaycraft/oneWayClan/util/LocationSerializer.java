package net.onewaycraft.oneWayClan.util;

import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;

public final class LocationSerializer {

    private LocationSerializer() {}

    public static String serialize(Location loc) {
        return loc.getWorld().getName() + ";" +
                loc.getX() + ";" +
                loc.getY() + ";" +
                loc.getZ() + ";" +
                loc.getYaw() + ";" +
                loc.getPitch();
    }

    public static Location deserialize(String str, Server server) {
        String[] parts = str.split(";");
        if (parts.length != 6) return null;

        World world = server.getWorld(parts[0]);
        if (world == null) return null;

        try {
            double x = Double.parseDouble(parts[1]);
            double y = Double.parseDouble(parts[2]);
            double z = Double.parseDouble(parts[3]);
            float yaw = Float.parseFloat(parts[4]);
            float pitch = Float.parseFloat(parts[5]);
            return new Location(world, x, y, z, yaw, pitch);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
