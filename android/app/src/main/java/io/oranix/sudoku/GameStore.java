package io.oranix.sudoku;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.CRC32;

/** One atomic, app-private file per game. Most recently played games sort first. */
public final class GameStore {
    // A recreated Activity queues its read after the previous Activity's saves.
    // Only this worker touches session files and the in-process recovery map.
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Map<File, byte[]> unsaved = new HashMap<>();
    private static final Set<File> damaged = new HashSet<>();
    private static long latestOrder;
    private static final int HEADER = Long.BYTES + Integer.BYTES;

    private final File directory;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile Runnable onError;

    public GameStore(Context context) {
        directory = new File(context.getFilesDir(), "games");
    }

    public void setOnError(Runnable callback) { onError = callback; }

    private void reportError() {
        main.post(() -> {
            Runnable callback = onError;
            if (callback != null) callback.run();
        });
    }

    /** Call at startup. Ordering is stored with each snapshot, avoiding a stale index file. */
    public List<Game> load() {
        try {
            return IO.submit(this::readAll).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            // Report the failure without deleting anything or writing an empty history.
        }
        reportError();
        return new ArrayList<>();
    }

    private List<Game> readAll() {
        Set<File> files = new HashSet<>();
        File[] entries = directory.listFiles();
        if (entries == null && directory.exists()) reportError();
        if (entries != null) {
            for (File entry : entries) {
                String name = entry.getName();
                // Older Android releases retain the last good copy as a .bak file.
                if (name.endsWith(".bak")) name = name.substring(0, name.length() - 4);
                if (name.endsWith(".sav")) files.add(new File(directory, name));
            }
        }
        for (File file : unsaved.keySet()) {
            if (directory.equals(file.getParentFile())) files.add(file);
        }

        List<Game> games = new ArrayList<>();
        Map<Long, Long> order = new HashMap<>();
        boolean failed = false;
        for (File file : files) {
            try {
                byte[] bytes = unsaved.get(file);
                if (bytes == null) bytes = new AtomicFile(file).readFully();
                else failed = true; // Last save failed, but it is still available in this process.
                if (bytes.length <= HEADER) throw new IOException("Truncated game");
                ByteBuffer input = ByteBuffer.wrap(bytes);
                long lastPlayed = input.getLong();
                int checksum = input.getInt();
                if (checksum != checksum(bytes)) throw new IOException("Invalid game checksum");
                Game game = Game.deserialize(new String(bytes, HEADER, bytes.length - HEADER,
                        StandardCharsets.US_ASCII));
                if (!file.equals(fileFor(game.startedAt))) throw new IOException("Mismatched game ID");
                latestOrder = Math.max(latestOrder, lastPlayed);
                order.put(game.startedAt, lastPlayed);
                games.add(game);
                damaged.remove(file);
            } catch (IOException | IllegalArgumentException e) {
                damaged.add(file);
                failed = true;
            }
        }
        if (failed) reportError();
        games.sort((a, b) -> Long.compare(order.get(b.startedAt), order.get(a.startedAt)));
        return games;
    }

    private File fileFor(long id) { return new File(directory, id + ".sav"); }

    public void save(Game game) {
        File file = fileFor(game.startedAt);
        // Freeze the board and its history before another gesture can mutate them.
        String snapshot = game.serialize();
        IO.execute(() -> write(file, snapshot));
    }

    private void write(File file, String snapshot) {
        if (damaged.contains(file)) {
            reportError();
            return;
        }
        latestOrder = Math.max(System.currentTimeMillis(), latestOrder + 1);
        byte[] data = snapshot.getBytes(StandardCharsets.US_ASCII);
        ByteBuffer output = ByteBuffer.allocate(HEADER + data.length);
        output.putLong(latestOrder).putInt(0).put(data);
        byte[] bytes = output.array();
        output.putInt(Long.BYTES, checksum(bytes));
        AtomicFile target = new AtomicFile(file);
        FileOutputStream stream = null;
        try {
            stream = target.startWrite();
            stream.write(bytes);
            stream.getFD().sync();
            target.finishWrite(stream);
            unsaved.remove(file);
        } catch (IOException e) {
            if (stream != null) target.failWrite(stream);
            unsaved.put(file, bytes);
            reportError();
        }
    }

    private static int checksum(byte[] bytes) {
        CRC32 crc = new CRC32();
        crc.update(bytes, 0, Long.BYTES);
        crc.update(bytes, HEADER, bytes.length - HEADER);
        return (int) crc.getValue();
    }

    /** Release the UI listener while letting already queued saves complete. */
    public void close() { onError = null; }
}
