package it.andrea.karaokelyricseditor;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;

public final class Lyrics3v2Writer {

    private static final byte[] LYRICS_BEGIN = "LYRICSBEGIN".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] LYRICS_END = "LYRICS200".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] ID3V1_HEADER = "TAG".getBytes(StandardCharsets.US_ASCII);
    private static final int ID3V1_LENGTH = 128;
    private static final int FIELD_SIZE_DIGITS = 5;
    private static final int BLOCK_SIZE_DIGITS = 6;
    private static final int MAX_FIELD_SIZE = 99_999;
    private static final int MAX_BLOCK_SIZE = 999_999;
    private static final Pattern TIMESTAMP_PATTERN = Pattern.compile("\\[\\d{2}:\\d{2}\\]");

    private Lyrics3v2Writer() {
    }

    public static void writeLyrics(Path inputMp3Path, Path outputMp3Path, String lyrics) throws IOException {
        replaceFile(outputMp3Path, buildMp3(inputMp3Path, lyrics));
    }

    public static void writeLyricsInPlace(Path mp3Path, String lyrics) throws IOException {
        replaceFileInPlace(mp3Path, buildMp3(mp3Path, lyrics));
    }

    private static byte[] buildMp3(Path inputMp3Path, String lyrics) throws IOException {
        byte[] original = Files.readAllBytes(inputMp3Path);
        boolean hasId3v1 = hasId3v1Tag(original);
        int id3v1Start = hasId3v1 ? original.length - ID3V1_LENGTH : original.length;
        int existingLyricsStart = findLyricsBlockStart(original, id3v1Start);
        int audioEnd = existingLyricsStart < 0 ? id3v1Start : existingLyricsStart;

        String normalizedLyrics = normalizeLineEndings(lyrics);
        boolean hasLyrics = !normalizedLyrics.isBlank();
        byte[] lyricsBlock = hasLyrics ? buildLyricsBlock(normalizedLyrics) : new byte[0];
        byte[] id3v1 = hasId3v1
                ? Arrays.copyOfRange(original, id3v1Start, original.length)
                : hasLyrics ? createEmptyId3v1Tag() : new byte[0];

        long outputLength = (long) audioEnd + lyricsBlock.length + id3v1.length;
        if (outputLength > Integer.MAX_VALUE) {
            throw new IOException("The Lyrics3v2 output is too large to assemble.");
        }

        ByteArrayOutputStream output = new ByteArrayOutputStream((int) outputLength);
        output.write(original, 0, audioEnd);
        output.write(lyricsBlock);
        output.write(id3v1);
        return output.toByteArray();
    }

    private static byte[] buildLyricsBlock(String lyrics) throws IOException {
        byte[] lyricsData = encodeLyrics(serializeLineEndings(lyrics));
        if (lyricsData.length > MAX_FIELD_SIZE) {
            throw new IOException("Lyrics exceed the Lyrics3v2 LYR field size limit.");
        }

        boolean hasTimestamps = TIMESTAMP_PATTERN.matcher(lyrics).find();
        byte[] indications = new byte[] {
                '1',
                hasTimestamps ? (byte) '1' : (byte) '0',
                '0'
        };

        ByteArrayOutputStream block = new ByteArrayOutputStream();
        block.write(LYRICS_BEGIN);
        writeField(block, "IND", indications);
        writeField(block, "LYR", lyricsData);

        int blockSize = block.size();
        if (blockSize > MAX_BLOCK_SIZE) {
            throw new IOException("Lyrics exceed the Lyrics3v2 block size limit.");
        }
        writeAscii(block, String.format(Locale.ROOT, "%06d", blockSize));
        block.write(LYRICS_END);
        return block.toByteArray();
    }

    private static void writeField(ByteArrayOutputStream output, String fieldId, byte[] data)
            throws IOException {
        if (data.length > MAX_FIELD_SIZE) {
            throw new IOException("Lyrics3v2 field " + fieldId + " exceeds its size limit.");
        }
        writeAscii(output, fieldId);
        writeAscii(output, String.format(Locale.ROOT, "%05d", data.length));
        output.write(data);
    }

    private static byte[] encodeLyrics(String lyrics) throws IOException {
        try {
            ByteBuffer encoded = StandardCharsets.ISO_8859_1.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(CharBuffer.wrap(lyrics));
            byte[] bytes = new byte[encoded.remaining()];
            encoded.get(bytes);
            for (byte value : bytes) {
                int unsignedValue = value & 0xFF;
                if (unsignedValue == 0 || unsignedValue == 0xFF) {
                    throw new IOException("Lyrics contain characters outside the Lyrics3v2 data range.");
                }
            }
            return bytes;
        } catch (CharacterCodingException e) {
            throw new IOException("Lyrics contain characters not supported by ISO-8859-1.", e);
        }
    }

    private static String normalizeLineEndings(String text) {
        return text == null ? "" : text.replace("\r\n", "\n").replace('\r', '\n');
    }

    private static String serializeLineEndings(String text) {
        return text.replace("\n", "\r\n");
    }

    private static boolean hasId3v1Tag(byte[] data) {
        return data.length >= ID3V1_LENGTH
                && matches(data, data.length - ID3V1_LENGTH, ID3V1_HEADER);
    }

    private static int findLyricsBlockStart(byte[] data, int end) {
        int sizeStart = end - LYRICS_END.length - BLOCK_SIZE_DIGITS;
        if (sizeStart < 0 || !matches(data, end - LYRICS_END.length, LYRICS_END)
                || !isDigits(data, sizeStart, BLOCK_SIZE_DIGITS)) {
            return -1;
        }

        int blockSize = parseDigits(data, sizeStart, BLOCK_SIZE_DIGITS);
        int blockStart = sizeStart - blockSize;
        int blockEnd = sizeStart;
        if (blockSize < LYRICS_BEGIN.length || blockStart < 0
                || !matches(data, blockStart, LYRICS_BEGIN)
                || !hasValidFields(data, blockStart + LYRICS_BEGIN.length, blockEnd)) {
            return -1;
        }
        return blockStart;
    }

    private static boolean hasValidFields(byte[] data, int offset, int end) {
        boolean hasField = false;
        while (offset < end) {
            if (end - offset < 3 + FIELD_SIZE_DIGITS) {
                return false;
            }
            int fieldSizeStart = offset + 3;
            if (!isDigits(data, fieldSizeStart, FIELD_SIZE_DIGITS)) {
                return false;
            }
            int fieldSize = parseDigits(data, fieldSizeStart, FIELD_SIZE_DIGITS);
            offset = fieldSizeStart + FIELD_SIZE_DIGITS + fieldSize;
            if (offset > end) {
                return false;
            }
            hasField = true;
        }
        return hasField && offset == end;
    }

    private static boolean isDigits(byte[] data, int offset, int length) {
        if (offset < 0 || length < 0 || offset + length > data.length) {
            return false;
        }
        for (int i = offset; i < offset + length; i++) {
            if (data[i] < '0' || data[i] > '9') {
                return false;
            }
        }
        return true;
    }

    private static int parseDigits(byte[] data, int offset, int length) {
        int value = 0;
        for (int i = offset; i < offset + length; i++) {
            value = value * 10 + data[i] - '0';
        }
        return value;
    }

    private static boolean matches(byte[] data, int offset, byte[] expected) {
        if (offset < 0 || offset + expected.length > data.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if (data[offset + i] != expected[i]) {
                return false;
            }
        }
        return true;
    }

    private static byte[] createEmptyId3v1Tag() {
        byte[] tag = new byte[ID3V1_LENGTH];
        System.arraycopy(ID3V1_HEADER, 0, tag, 0, ID3V1_HEADER.length);
        return tag;
    }

    private static void writeAscii(ByteArrayOutputStream output, String value) {
        output.write(value.getBytes(StandardCharsets.US_ASCII), 0, value.length());
    }

    private static void replaceFile(Path destination, byte[] data) throws IOException {
        Path absoluteDestination = destination.toAbsolutePath();
        Path temporaryFile = Files.createTempFile(absoluteDestination.getParent(), "lyrics3v2-", ".tmp");
        IOException failure = null;
        try {
            Files.write(temporaryFile, data);
            Files.move(temporaryFile, absoluteDestination,
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            failure = new IOException(
                    "This file system does not support safe atomic replacement; the destination file was left unchanged.",
                    e);
            throw failure;
        } catch (IOException e) {
            failure = e;
            throw e;
        } finally {
            try {
                Files.deleteIfExists(temporaryFile);
            } catch (IOException cleanupFailure) {
                if (failure != null) {
                    failure.addSuppressed(cleanupFailure);
                } else {
                    throw cleanupFailure;
                }
            }
        }

    }

    private static void replaceFileInPlace(Path destination, byte[] data) throws IOException {
        Path absoluteDestination = destination.toRealPath();
        Path parent = absoluteDestination.getParent();
        if (parent == null) {
            throw new IOException("The MP3 file does not have a parent directory.");
        }

        Path temporaryFile = Files.createTempFile(parent, "lyrics3v2-", ".tmp");
        Path backupFile = null;
        boolean keepBackup = false;
        IOException failure = null;
        try {
            writeAndSync(temporaryFile, data);
            backupFile = Files.createTempFile(parent, "lyrics3v2-backup-", ".bak");
            Files.copy(absoluteDestination, backupFile, StandardCopyOption.REPLACE_EXISTING);
            syncFile(backupFile);

            try {
                writeFileContents(absoluteDestination, data);
                if (Files.mismatch(temporaryFile, absoluteDestination) != -1) {
                    throw new IOException("The in-place Lyrics3v2 write could not be verified.");
                }
            } catch (IOException replacementFailure) {
                try {
                    if (!Files.exists(absoluteDestination)
                            || Files.mismatch(backupFile, absoluteDestination) != -1) {
                        writeFileContents(absoluteDestination, Files.readAllBytes(backupFile));
                    }
                    if (Files.mismatch(backupFile, absoluteDestination) != -1) {
                        throw new IOException("The original MP3 restore could not be verified.");
                    }
                } catch (IOException restoreFailure) {
                    keepBackup = true;
                    IOException unrecoveredFailure = new IOException(
                            "The in-place save failed and the original could not be restored. "
                                    + "The recovery copy is at: " + backupFile,
                            replacementFailure);
                    unrecoveredFailure.addSuppressed(restoreFailure);
                    throw unrecoveredFailure;
                }
                throw new IOException("The in-place save failed; the original MP3 was preserved.",
                        replacementFailure);
            }
        } catch (IOException e) {
            failure = e;
            throw e;
        } finally {
            IOException cleanupFailure = null;
            boolean temporaryRemains = false;
            boolean backupRemains = false;
            try {
                Files.deleteIfExists(temporaryFile);
            } catch (IOException e) {
                cleanupFailure = e;
                temporaryRemains = true;
            }

            if (backupFile != null && !keepBackup) {
                try {
                    Files.deleteIfExists(backupFile);
                } catch (IOException e) {
                    if (cleanupFailure == null) {
                        cleanupFailure = e;
                    } else {
                        cleanupFailure.addSuppressed(e);
                    }
                    backupRemains = true;
                }
            }

            if (cleanupFailure != null) {
                if (failure != null) {
                    failure.addSuppressed(cleanupFailure);
                } else {
                    String remainingFiles = temporaryRemains ? temporaryFile.toString() : "";
                    if (backupRemains) {
                        remainingFiles = remainingFiles.isEmpty()
                                ? backupFile.toString()
                                : remainingFiles + ", " + backupFile;
                    }
                    throw new IOException(
                            "The Lyrics3v2 save completed, but temporary files remain: " + remainingFiles,
                            cleanupFailure);
                }
            }
        }
    }

    private static void writeAndSync(Path path, byte[] data) throws IOException {
        Files.write(path, data, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
        syncFile(path);
    }

    private static void writeFileContents(Path path, byte[] data) throws IOException {
        try (FileChannel channel = FileChannel.open(path, StandardOpenOption.CREATE,
                StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            ByteBuffer contents = ByteBuffer.wrap(data);
            while (contents.hasRemaining()) {
                channel.write(contents);
            }
            channel.force(true);
        }
    }

    private static void syncFile(Path path) throws IOException {
        try (FileChannel channel = FileChannel.open(path, StandardOpenOption.WRITE)) {
            channel.force(true);
        }
    }
}
