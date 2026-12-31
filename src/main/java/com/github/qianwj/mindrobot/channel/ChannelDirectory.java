package com.github.qianwj.mindrobot.channel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;

/** Server-thread directory shared by all dimensions of one save. Only the directory mutates its entries. */
public final class ChannelDirectory extends WorldSavedData {

    private static final String DATA_KEY = "mindrobot_channels";
    private static final int SQUAD_LIMIT = 32;
    private final Map<String, String> names = new HashMap<>();
    private final Map<String, Channel> channels = new LinkedHashMap<>();
    private final Map<String, Channel> deployed = new HashMap<>();
    private final Map<String, Squad> squads = new LinkedHashMap<>();
    private final Map<String, Squad> memberships = new HashMap<>();
    private int nextNumber = 1;

    // MapStorage instantiates saved data through this public constructor.
    public ChannelDirectory(String name) {
        super(name);
    }

    public static ChannelDirectory get(World world) {
        if (world.isRemote) throw new IllegalStateException("Channel directory is server-only");
        ChannelDirectory directory = (ChannelDirectory) world.loadItemData(ChannelDirectory.class, DATA_KEY);
        if (directory == null) {
            directory = new ChannelDirectory(DATA_KEY);
            world.setItemData(DATA_KEY, directory);
        }
        return directory;
    }

    public static final class Channel {

        public final String id;
        public final String owner;
        public final int number;
        public String name;
        public boolean shared;
        public String robot = "";
        public boolean depleted;
        public int x, y, z, dimension;

        private Channel(String id, String owner, int number) {
            this.id = id;
            this.owner = owner;
            this.number = number;
        }

        private void clearLocation() {
            depleted = false;
            x = y = z = dimension = 0;
        }
    }

    public static final class Squad {

        public final String id;
        public final String leader;
        public final String name;
        private final Set<String> roster = new LinkedHashSet<>();
        private final Set<String> pending = new LinkedHashSet<>();
        public final Set<String> members = Collections.unmodifiableSet(roster);
        public final Set<String> invited = Collections.unmodifiableSet(pending);

        private Squad(String id, String leader, String name) {
            this.id = id;
            this.leader = leader;
            this.name = name;
            roster.add(leader);
        }
    }

    public void seen(String player, String name) {
        if (!present(player) || !present(name) || name.equals(names.get(player))) return;
        names.put(player, name);
        markDirty();
    }

    public String playerName(String player) {
        return names.getOrDefault(player, player);
    }

    public Channel channel(String id) {
        return channels.get(id);
    }

    public Channel robot(String robotId) {
        return deployed.get(robotId);
    }

    public List<Channel> visible(String player) {
        List<Channel> result = new ArrayList<>();
        for (Channel channel : channels.values()) {
            if (mayUse(player, channel)) result.add(channel);
        }
        return result;
    }

    public List<Channel> owned(String player) {
        List<Channel> result = new ArrayList<>();
        for (Channel channel : channels.values()) {
            if (channel.owner.equals(player)) result.add(channel);
        }
        return result;
    }

    public boolean mayUse(String player, Channel channel) {
        if (channel == null || channels.get(channel.id) != channel) return false;
        if (channel.owner.equals(player)) return true;
        Squad squad = squad(player);
        return channel.shared && squad != null && squad == squad(channel.owner);
    }

    private static boolean present(String value) {
        return value != null && !value.isEmpty();
    }

    private static boolean validName(String name) {
        if (!present(name) || name.length() > 20) return false;
        boolean visible = false;
        for (int i = 0; i < name.length(); ++i) {
            char c = name.charAt(i);
            if (c == '\u00a7' || Character.isISOControl(c)
                || Character.isSurrogate(c)
                || Character.getType(c) == Character.FORMAT
                || c == '\u2028'
                || c == '\u2029') return false;
            if (!Character.isSpaceChar(c)) visible = true;
        }
        return visible;
    }

    /** Only a blank chip allocates a new identity. A missing or foreign ID never claims an existing channel. */
    public Channel configure(String player, String chipId, String name, boolean shared) {
        if (!present(player) || chipId == null) return null;
        Channel channel = channel(chipId);
        if (!chipId.isEmpty() && !canDeploy(player, chipId)) return null;
        if (channel == null) channel = new Channel(
            UUID.randomUUID()
                .toString(),
            player,
            nextNumber);
        if (!update(channel, name, shared)) return null;
        if (chipId.isEmpty()) {
            channels.put(channel.id, channel);
            ++nextNumber;
        }
        return channel;
    }

    public boolean editInstalled(String player, String chipId, String robotId, String name, boolean shared) {
        Channel channel = installed(chipId, robotId);
        return channel != null && channel.owner.equals(player) && update(channel, name, shared);
    }

    private boolean update(Channel channel, String name, boolean shared) {
        if (!validName(name) || shared && squad(channel.owner) == null) return false;
        String label = name.trim();
        for (Channel other : channels.values()) {
            if (other != channel && channel.owner.equals(other.owner) && label.equalsIgnoreCase(other.name))
                return false;
        }
        channel.name = label;
        channel.shared = shared;
        markDirty();
        return true;
    }

    public boolean canDeploy(String player, String chipId) {
        Channel channel = channel(chipId);
        return channel != null && channel.owner.equals(player) && channel.robot.isEmpty();
    }

    public boolean deploy(String player, String chipId, String robotId) {
        if (!canDeploy(player, chipId) || !present(robotId) || deployed.containsKey(robotId)) return false;
        Channel channel = channel(chipId);
        channel.robot = robotId;
        deployed.put(robotId, channel);
        markDirty();
        return true;
    }

    private Channel installed(String chipId, String robotId) {
        Channel channel = deployed.get(robotId);
        return channel != null && channel.id.equals(chipId) ? channel : null;
    }

    public void remove(String chipId, String robotId) {
        Channel channel = installed(chipId, robotId);
        if (channel == null) return;
        deployed.remove(robotId);
        channel.robot = "";
        channel.clearLocation();
        markDirty();
    }

    public void deplete(String chipId, String robotId, int x, int y, int z, int dimension) {
        Channel channel = installed(chipId, robotId);
        if (channel == null || channel.depleted) return;
        channel.depleted = true;
        channel.x = x;
        channel.y = y;
        channel.z = z;
        channel.dimension = dimension;
        markDirty();
    }

    public void powered(String chipId, String robotId) {
        Channel channel = installed(chipId, robotId);
        if (channel == null || !channel.depleted) return;
        channel.clearLocation();
        markDirty();
    }

    public Squad squad(String player) {
        return memberships.get(player);
    }

    public List<Squad> invitations(String player) {
        List<Squad> result = new ArrayList<>();
        for (Squad squad : squads.values()) {
            if (squad.invited.contains(player)) result.add(squad);
        }
        return result;
    }

    public boolean create(String player, String name) {
        if (!present(player) || squad(player) != null || !validName(name)) return false;
        Squad squad = new Squad(
            UUID.randomUUID()
                .toString(),
            player,
            name.trim());
        squads.put(squad.id, squad);
        join(player, squad);
        return true;
    }

    public boolean invite(String leader, String target) {
        Squad squad = squad(leader);
        if (squad == null || !squad.leader.equals(leader)
            || !present(target)
            || squad(target) != null
            || squad.members.size() >= SQUAD_LIMIT
            || squad.invited.size() >= SQUAD_LIMIT
            || invitations(target).size() >= SQUAD_LIMIT
            || !squad.pending.add(target)) return false;
        markDirty();
        return true;
    }

    public boolean answer(String target, String squadId, boolean accept) {
        Squad squad = squads.get(squadId);
        if (squad == null || !squad.invited.contains(target)) return false;
        if (accept) {
            if (squad(target) != null || squad.members.size() >= SQUAD_LIMIT) return false;
            join(target, squad);
        } else {
            squad.pending.remove(target);
            markDirty();
        }
        return true;
    }

    private void join(String player, Squad squad) {
        for (Squad other : squads.values()) other.pending.remove(player);
        squad.roster.add(player);
        memberships.put(player, squad);
        markDirty();
    }

    public boolean kick(String leader, String target) {
        Squad squad = squad(leader);
        if (squad == null || !squad.leader.equals(leader) || squad.leader.equals(target)) return false;
        if (squad.pending.remove(target)) {
            markDirty();
            return true;
        }
        return squad(target) == squad && leave(target);
    }

    public boolean leave(String player) {
        Squad squad = squad(player);
        if (squad == null || squad.leader.equals(player)) return false;
        squad.roster.remove(player);
        memberships.remove(player);
        for (Channel channel : owned(player)) channel.shared = false;
        markDirty();
        return true;
    }

    public boolean disband(String leader) {
        Squad squad = squad(leader);
        if (squad == null || !squad.leader.equals(leader)) return false;
        for (Channel channel : channels.values()) {
            if (squad.members.contains(channel.owner)) channel.shared = false;
        }
        for (String member : squad.members) memberships.remove(member);
        squads.remove(squad.id);
        markDirty();
        return true;
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        NBTTagCompound players = new NBTTagCompound();
        for (Map.Entry<String, String> player : names.entrySet()) {
            players.setString(player.getKey(), player.getValue());
        }
        tag.setTag("Players", players);
        NBTTagList groups = new NBTTagList();
        for (Squad squad : squads.values()) {
            NBTTagCompound data = new NBTTagCompound();
            data.setString("Id", squad.id);
            data.setString("Name", squad.name);
            data.setString("Leader", squad.leader);
            data.setTag("Members", writeIds(squad.members));
            data.setTag("Invited", writeIds(squad.invited));
            groups.appendTag(data);
        }
        tag.setTag("Squads", groups);
        NBTTagList entries = new NBTTagList();
        for (Channel channel : channels.values()) {
            NBTTagCompound data = new NBTTagCompound();
            data.setString("Id", channel.id);
            data.setString("Name", channel.name);
            data.setString("Owner", channel.owner);
            data.setInteger("Number", channel.number);
            data.setString("Robot", channel.robot);
            Squad squad = squad(channel.owner);
            if (channel.shared && squad != null) data.setString("Squad", squad.id);
            if (channel.depleted) {
                data.setIntArray("Depletion", new int[] { channel.x, channel.y, channel.z, channel.dimension });
            }
            entries.appendTag(data);
        }
        tag.setTag("Channels", entries);
    }

    private static NBTTagList writeIds(Set<String> ids) {
        NBTTagList list = new NBTTagList();
        for (String id : ids) list.appendTag(new NBTTagString(id));
        return list;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        names.clear();
        squads.clear();
        memberships.clear();
        channels.clear();
        deployed.clear();
        nextNumber = 1;
        NBTTagCompound players = tag.getCompoundTag("Players");
        for (String id : players.func_150296_c()) names.put(id, players.getString(id));
        NBTTagList groups = tag.getTagList("Squads", 10);
        for (int i = 0; i < groups.tagCount(); ++i) {
            NBTTagCompound data = groups.getCompoundTagAt(i);
            String id = data.getString("Id");
            String leader = data.getString("Leader");
            if (!present(id) || squads.containsKey(id) || !present(leader) || squad(leader) != null) continue;
            Squad squad = new Squad(id, leader, data.getString("Name"));
            squads.put(id, squad);
            memberships.put(leader, squad);
            NBTTagList members = data.getTagList("Members", 8);
            for (int j = 0; j < members.tagCount() && squad.members.size() < SQUAD_LIMIT; ++j) {
                String player = members.getStringTagAt(j);
                if (present(player) && memberships.putIfAbsent(player, squad) == null) squad.roster.add(player);
            }
            NBTTagList invited = data.getTagList("Invited", 8);
            for (int j = 0; j < invited.tagCount() && squad.invited.size() < SQUAD_LIMIT; ++j) {
                String player = invited.getStringTagAt(j);
                if (present(player)) squad.pending.add(player);
            }
        }
        for (Squad squad : squads.values()) squad.pending.removeAll(memberships.keySet());
        NBTTagList entries = tag.getTagList("Channels", 10);
        for (int i = 0; i < entries.tagCount(); ++i) {
            NBTTagCompound data = entries.getCompoundTagAt(i);
            String id = data.getString("Id");
            String owner = data.getString("Owner");
            if (!present(id) || channels.containsKey(id) || !present(owner)) continue;
            Channel channel = new Channel(id, owner, data.getInteger("Number"));
            nextNumber = Math.max(nextNumber, channel.number + 1);
            channel.name = data.getString("Name");
            Squad squad = squad(owner);
            channel.shared = squad != null && squad.id.equals(data.getString("Squad"));
            String robot = data.getString("Robot");
            if (present(robot) && deployed.putIfAbsent(robot, channel) == null) {
                channel.robot = robot;
                int[] location = data.getIntArray("Depletion");
                if (location.length == 4) {
                    channel.depleted = true;
                    channel.x = location[0];
                    channel.y = location[1];
                    channel.z = location[2];
                    channel.dimension = location[3];
                }
            }
            channels.put(id, channel);
        }
    }
}
