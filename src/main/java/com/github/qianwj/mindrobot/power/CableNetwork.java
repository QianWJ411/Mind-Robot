package com.github.qianwj.mindrobot.power;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.qianwj.mindrobot.assembly.AssemblyPower;

final class CableNetwork {

    private static final int MAX_CABLES = 256;

    private CableNetwork() {}

    static int supply(World world, CablePower start, int offered, int[] nextReceiver, int port) {
        long tick = world.getTotalWorldTime();
        if (offered <= 0 || start.available(tick) <= 0) return 0;
        List<Outlet> outlets = findOutlets(world, start, tick);
        int count = outlets.size();
        if (count == 0) return 0;

        int used = 0;
        int first = nextReceiver[port] % count;
        for (int offset = 0; offset < count && used < offered; offset++) {
            int index = (first + offset) % count;
            Outlet outlet = outlets.get(index);
            int available = offered - used;
            for (Path path = outlet.path; path != null && available > 0; path = path.previous) {
                available = Math.min(available, path.cable.available(tick));
            }
            int accepted = outlet.receiver.receiveNativeEu(outlet.side, available);
            if (accepted <= 0) continue;
            for (Path path = outlet.path; path != null; path = path.previous) {
                path.cable.transfer(tick, accepted);
            }
            used += accepted;
            nextReceiver[port] = index + 1;
        }
        return used;
    }

    private static List<Outlet> findOutlets(World world, CablePower start, long tick) {
        List<Outlet> outlets = new ArrayList<>();
        Set<AssemblyPower> receivers = new HashSet<>();
        Set<CablePower> visited = new HashSet<>();
        Queue<Path> queue = new ArrayDeque<>();
        visited.add(start);
        queue.add(new Path(start, null));
        while (!queue.isEmpty()) {
            Path path = queue.remove();
            CablePower cable = path.cable;
            for (ForgeDirection direction : ForgeDirection.VALID_DIRECTIONS) {
                int x = cable.xCoord + direction.offsetX;
                int y = cable.yCoord + direction.offsetY;
                int z = cable.zCoord + direction.offsetZ;
                if (!world.blockExists(x, y, z) || !CableBlock.connectsTo(world.getBlock(x, y, z))) continue;
                TileEntity neighbor = world.getTileEntity(x, y, z);
                if (neighbor == null || neighbor.isInvalid()) continue;
                if (neighbor instanceof CablePower && visited.size() < MAX_CABLES) {
                    CablePower next = (CablePower) neighbor;
                    if (next.available(tick) > 0 && visited.add(next)) queue.add(new Path(next, path));
                } else if (neighbor instanceof AssemblyPower && receivers.add((AssemblyPower) neighbor)) {
                    outlets.add(new Outlet((AssemblyPower) neighbor, direction.getOpposite(), path));
                }
            }
        }
        return outlets;
    }

    private static final class Path {

        final CablePower cable;
        final Path previous;

        Path(CablePower cable, Path previous) {
            this.cable = cable;
            this.previous = previous;
        }
    }

    private static final class Outlet {

        final AssemblyPower receiver;
        final ForgeDirection side;
        final Path path;

        Outlet(AssemblyPower receiver, ForgeDirection side, Path path) {
            this.receiver = receiver;
            this.side = side;
            this.path = path;
        }
    }
}
