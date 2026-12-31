package com.github.qianwj.mindrobot.channel;

import static cpw.mods.fml.common.network.ByteBufUtils.readUTF8String;
import static cpw.mods.fml.common.network.ByteBufUtils.writeUTF8String;

import java.util.ArrayList;
import java.util.List;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** A single authorized page, never the server directory. */
public final class ChannelView implements IMessage {

    static final int PAGE_SIZE = 5;
    public int session;
    public boolean opening, chip, leader, shared, squadTab;
    public String chipId = "", chipName = "", boundId = "", boundName = "", squadName = "", self = "", message = "";
    public int page, pages = 1;
    public final List<Row> rows = new ArrayList<>();
    public final List<Person> members = new ArrayList<>();
    public final List<Person> invitations = new ArrayList<>();

    public static final class Row {

        public final String id, name, owner, status;
        public final int number;

        Row(String id, String name, String owner, String status, int number) {
            this.id = id;
            this.name = name;
            this.owner = owner;
            this.status = status;
            this.number = number;
        }
    }

    public static final class Person {

        public final String id, name;
        public final boolean leader;

        Person(String id, String name, boolean leader) {
            this.id = id;
            this.name = name;
            this.leader = leader;
        }
    }

    @Override
    public void toBytes(ByteBuf out) {
        out.writeInt(session)
            .writeBoolean(opening)
            .writeBoolean(chip)
            .writeBoolean(leader)
            .writeBoolean(shared)
            .writeBoolean(squadTab)
            .writeInt(page)
            .writeInt(pages);
        writeUTF8String(out, chipId);
        writeUTF8String(out, chipName);
        writeUTF8String(out, boundId);
        writeUTF8String(out, boundName);
        writeUTF8String(out, squadName);
        writeUTF8String(out, self);
        writeUTF8String(out, message);
        out.writeByte(rows.size());
        for (Row row : rows) {
            writeUTF8String(out, row.id);
            writeUTF8String(out, row.name);
            writeUTF8String(out, row.owner);
            writeUTF8String(out, row.status);
            out.writeInt(row.number);
        }
        writePeople(out, members);
        writePeople(out, invitations);
    }

    @Override
    public void fromBytes(ByteBuf in) {
        session = in.readInt();
        opening = in.readBoolean();
        chip = in.readBoolean();
        leader = in.readBoolean();
        shared = in.readBoolean();
        squadTab = in.readBoolean();
        page = in.readInt();
        pages = in.readInt();
        chipId = readUTF8String(in);
        chipName = readUTF8String(in);
        boundId = readUTF8String(in);
        boundName = readUTF8String(in);
        squadName = readUTF8String(in);
        self = readUTF8String(in);
        message = readUTF8String(in);
        for (int n = in.readUnsignedByte(); n > 0; n--) {
            rows.add(
                new Row(readUTF8String(in), readUTF8String(in), readUTF8String(in), readUTF8String(in), in.readInt()));
        }
        readPeople(in, members);
        readPeople(in, invitations);
    }

    private static void writePeople(ByteBuf out, List<Person> people) {
        out.writeByte(people.size());
        for (Person person : people) {
            writeUTF8String(out, person.id);
            writeUTF8String(out, person.name);
            out.writeBoolean(person.leader);
        }
    }

    private static void readPeople(ByteBuf in, List<Person> people) {
        for (int n = in.readUnsignedByte(); n > 0; n--) {
            people.add(new Person(readUTF8String(in), readUTF8String(in), in.readBoolean()));
        }
    }
}
