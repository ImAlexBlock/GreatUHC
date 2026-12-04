package io.github.greatericontop.greatuhc.worldgen;

/*
 * Copyright (C) 2023-present greateric.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty  of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

/**
 * Reads the section range of a world's saved chunks straight from its region files, before the world loads.
 * Starlight indexes stored light by section offset, so a chunk saved for a different world height throws
 * {@code IndexOutOfBoundsException} on its first load. Knowing the saved range lets the pack keep it valid.
 */
final class RegionProbe {

    /** 8 KiB region header: 1024 chunk locations plus timestamps. */
    private static final int HEADER_BYTES = 8 * 1024;
    /** Bounds startup I/O on large worlds; a normally generated world uses one range for every chunk. */
    private static final int MAX_REGIONS = 64;
    private static final int MAX_CHUNKS_PER_REGION = 4;
    /** A chunk that inflates past this is corrupt; skip it instead of risking an OOM. */
    private static final int MAX_CHUNK_BYTES = 32 * 1024 * 1024;

    private RegionProbe() {
    }

    /**
     * Block section range {@code {min, max}} over sampled chunks of {@code world/region}, or {@code null}
     * when the world has no saved chunks (or none could be read).
     */
    static int[] sectionRange(Path worldDir, Logger log) {
        Path regionDir = worldDir.resolve("region");
        if (!Files.isDirectory(regionDir)) {
            return null;
        }
        List<Path> regions;
        try (Stream<Path> files = Files.list(regionDir)) {
            regions = files.filter(path -> path.getFileName().toString().endsWith(".mca"))
                    .sorted()
                    .limit(MAX_REGIONS)
                    .toList();
        } catch (IOException e) {
            log.log(Level.WARNING, "Could not list the region files in " + regionDir, e);
            return null;
        }
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (Path region : regions) {
            int[] range = regionRange(region, log);
            if (range == null) {
                continue;
            }
            min = Math.min(min, range[0]);
            max = Math.max(max, range[1]);
        }
        if (min == Integer.MAX_VALUE) {
            if (!regions.isEmpty()) {
                log.warning("Could not read any chunk from " + regionDir
                        + "; the saved world height is unknown, so the configured one is kept");
            }
            return null;
        }
        return new int[]{min, max};
    }

    private static int[] regionRange(Path region, Logger log) {
        try (FileChannel channel = FileChannel.open(region, StandardOpenOption.READ)) {
            ByteBuffer header = ByteBuffer.allocate(HEADER_BYTES);
            while (header.hasRemaining()) {
                if (channel.read(header) < 0) {
                    break;
                }
            }
            if (header.position() < HEADER_BYTES) {
                return null;
            }
            int[] range = null;
            int sampled = 0;
            for (int i = 0; i < 1024 && sampled < MAX_CHUNKS_PER_REGION; i++) {
                int entry = header.getInt(i * 4);
                int offset = entry >>> 8;
                if (offset == 0 || (entry & 0xFF) == 0) {
                    continue;
                }
                int[] chunk = chunkRange(channel, (long) offset * 4096);
                if (chunk == null) {
                    log.fine("Skipped an unreadable chunk in " + region);
                    continue;
                }
                sampled++;
                if (range == null) {
                    range = chunk;
                } else {
                    range[0] = Math.min(range[0], chunk[0]);
                    range[1] = Math.max(range[1], chunk[1]);
                }
            }
            return range;
        } catch (IOException e) {
            log.warning("Could not inspect the region file " + region + ": " + e.getMessage());
            return null;
        }
    }

    private static int[] chunkRange(FileChannel channel, long offset) {
        try {
            ByteBuffer head = ByteBuffer.allocate(5);
            readFully(channel, head, offset);
            head.flip();
            int length = head.getInt();
            int compression = head.get() & 0xFF;
            if (length < 2 || length > MAX_CHUNK_BYTES) {
                return null;
            }
            ByteBuffer payload = ByteBuffer.allocate(length - 1);
            readFully(channel, payload, offset + 5);
            byte[] nbt = inflate(compression, payload.array());
            return nbt == null ? null : readSections(nbt);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static void readFully(FileChannel channel, ByteBuffer buffer, long position) throws IOException {
        while (buffer.hasRemaining()) {
            if (channel.read(buffer, position + buffer.position()) < 0) {
                throw new EOFException();
            }
        }
    }

    private static byte[] inflate(int compression, byte[] payload) {
        InputStream in;
        try {
            in = switch (compression) {
                case 1 -> new GZIPInputStream(new ByteArrayInputStream(payload));
                case 2 -> new InflaterInputStream(new ByteArrayInputStream(payload));
                case 3 -> null;
                default -> null;
            };
            if (in == null) {
                return compression == 3 ? payload : null;
            }
            try (in) {
                ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(payload.length * 4, 1 << 20));
                byte[] buffer = new byte[8192];
                int total = 0;
                int read;
                while ((read = in.read(buffer)) > 0) {
                    total += read;
                    if (total > MAX_CHUNK_BYTES) {
                        return null;
                    }
                    out.write(buffer, 0, read);
                }
                return out.toByteArray();
            }
        } catch (IOException e) {
            return null;
        }
    }

    /** Section Y range of one chunk; block sections when the chunk stores them, every section otherwise. */
    private static int[] readSections(byte[] data) throws EOFException {
        NbtReader reader = new NbtReader(data);
        if (reader.u1() != NbtReader.COMPOUND) {
            return null;
        }
        reader.name();
        Sections sections = new Sections();
        while (true) {
            int type = reader.u1();
            if (type == NbtReader.END) {
                break;
            }
            String name = reader.name();
            if ("sections".equals(name) && type == NbtReader.LIST) {
                readSectionList(reader, sections, false);
            } else if ("Level".equals(name) && type == NbtReader.COMPOUND) {
                readLegacyLevel(reader, sections);
            } else {
                reader.skip(type);
            }
        }
        return sections.finish();
    }

    /** Pre-1.18 chunks keep their sections in {@code Level.Sections}; every entry there holds blocks. */
    private static void readLegacyLevel(NbtReader reader, Sections sections) throws EOFException {
        while (true) {
            int type = reader.u1();
            if (type == NbtReader.END) {
                return;
            }
            String name = reader.name();
            if ("Sections".equals(name) && type == NbtReader.LIST) {
                readSectionList(reader, sections, true);
            } else {
                reader.skip(type);
            }
        }
    }

    private static void readSectionList(NbtReader reader, Sections sections, boolean legacy) throws EOFException {
        int elementType = reader.u1();
        int count = reader.i4();
        if (count < 0 || count > 1_000_000) {
            throw new EOFException();
        }
        if (elementType != NbtReader.COMPOUND) {
            for (int i = 0; i < count; i++) {
                reader.skip(elementType);
            }
            return;
        }
        for (int i = 0; i < count; i++) {
            int y = 0;
            boolean hasY = false;
            boolean blockStates = false;
            while (true) {
                int type = reader.u1();
                if (type == NbtReader.END) {
                    break;
                }
                String name = reader.name();
                if ("Y".equals(name) && type == NbtReader.BYTE) {
                    y = reader.i1();
                    hasY = true;
                } else if ("block_states".equals(name)) {
                    blockStates = type == NbtReader.COMPOUND;
                    reader.skip(type);
                } else {
                    reader.skip(type);
                }
            }
            if (hasY) {
                sections.add(y, legacy || blockStates);
            }
        }
    }

    private static final class Sections {
        private int blockMin = Integer.MAX_VALUE;
        private int blockMax = Integer.MIN_VALUE;
        private int anyMin = Integer.MAX_VALUE;
        private int anyMax = Integer.MIN_VALUE;

        void add(int y, boolean block) {
            anyMin = Math.min(anyMin, y);
            anyMax = Math.max(anyMax, y);
            if (block) {
                blockMin = Math.min(blockMin, y);
                blockMax = Math.max(blockMax, y);
            }
        }

        int[] finish() {
            if (blockMin != Integer.MAX_VALUE) {
                return new int[]{blockMin, blockMax};
            }
            if (anyMin != Integer.MAX_VALUE) {
                return new int[]{anyMin, anyMax};
            }
            return null;
        }
    }

    /** Minimal big-endian NBT reader: enough to walk a chunk and read the section Y values. */
    private static final class NbtReader {
        static final int END = 0;
        static final int BYTE = 1;
        static final int SHORT = 2;
        static final int INT = 3;
        static final int LONG = 4;
        static final int FLOAT = 5;
        static final int DOUBLE = 6;
        static final int BYTE_ARRAY = 7;
        static final int STRING = 8;
        static final int LIST = 9;
        static final int COMPOUND = 10;
        static final int INT_ARRAY = 11;
        static final int LONG_ARRAY = 12;

        private final byte[] data;
        private int pos;

        NbtReader(byte[] data) {
            this.data = data;
        }

        int u1() throws EOFException {
            require(1);
            return data[pos++] & 0xFF;
        }

        int i1() throws EOFException {
            require(1);
            return data[pos++];
        }

        int i4() throws EOFException {
            require(4);
            int value = ((data[pos] & 0xFF) << 24) | ((data[pos + 1] & 0xFF) << 16)
                    | ((data[pos + 2] & 0xFF) << 8) | (data[pos + 3] & 0xFF);
            pos += 4;
            return value;
        }

        String name() throws EOFException {
            require(2);
            int length = ((data[pos] & 0xFF) << 8) | (data[pos + 1] & 0xFF);
            pos += 2;
            require(length);
            String value = new String(data, pos, length, StandardCharsets.UTF_8);
            pos += length;
            return value;
        }

        void skip(int type) throws EOFException {
            switch (type) {
                case BYTE -> {
                    require(1);
                    pos++;
                }
                case SHORT -> {
                    require(2);
                    pos += 2;
                }
                case INT, FLOAT -> {
                    require(4);
                    pos += 4;
                }
                case LONG, DOUBLE -> {
                    require(8);
                    pos += 8;
                }
                case BYTE_ARRAY -> {
                    int length = i4();
                    require(length);
                    pos += length;
                }
                case STRING -> {
                    require(2);
                    int length = ((data[pos] & 0xFF) << 8) | (data[pos + 1] & 0xFF);
                    pos += 2;
                    require(length);
                    pos += length;
                }
                case LIST -> {
                    int element = u1();
                    int count = i4();
                    if (count < 0 || count > 1_000_000) {
                        throw new EOFException();
                    }
                    if (element == END) {
                        return;
                    }
                    for (int i = 0; i < count; i++) {
                        skip(element);
                    }
                }
                case COMPOUND -> {
                    while (true) {
                        int nested = u1();
                        if (nested == END) {
                            return;
                        }
                        name();
                        skip(nested);
                    }
                }
                case INT_ARRAY -> {
                    int count = i4();
                    require((long) count * 4);
                    pos += count * 4;
                }
                case LONG_ARRAY -> {
                    int count = i4();
                    require((long) count * 8);
                    pos += count * 8;
                }
                default -> throw new EOFException();
            }
        }

        private void require(long count) throws EOFException {
            if (count < 0 || pos + count > data.length) {
                throw new EOFException();
            }
        }
    }
}
