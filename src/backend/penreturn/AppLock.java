package penreturn;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.StandardOpenOption;

/**
 * data/app.lock: only one running copy may write the data files (spec 3).
 *
 * The guard is an operating-system lock on the file, which the system drops when the process dies, so a
 * running copy can never be cleared; on Windows the open file also cannot be deleted. We never delete it (deleting it would let two copies
 * lock two different files): a running copy writes a line into it and empties it on a normal exit or
 * Ctrl+C. Text in a file nobody has locked therefore means the last run crashed, and starting again
 * needs the user's confirmation.
 */
final class AppLock {
    /** Asked about a lock left by a crash; true = clear it and start. */
    interface Confirm {
        boolean clearStale(String path);
    }

    private final FileChannel channel;

    private AppLock(FileChannel channel) {
        this.channel = channel;
    }

    /** Takes the lock in this data folder, or throws an IOException whose message says why not. */
    static AppLock acquire(String dataDir, Confirm confirm) throws IOException {
        File file = new File(dataDir, "app.lock").getAbsoluteFile();
        FileChannel ch = open(file);
        boolean held = false;
        try {
            FileLock os;
            try { os = ch.tryLock(); }
            catch (OverlappingFileLockException e) { os = null; }
            if (os == null) throw new IOException("PenReturn is already running: another copy holds " + file + ". Close it first.");
            if (ch.size() > 0 && !confirm.clearStale(file.getPath()))
                throw new IOException("Not started. PenReturn did not close properly last time and left the lock file " + file
                        + ". Start it again and confirm that no other copy is running.");
            ch.truncate(0);
            ch.write(ByteBuffer.wrap(("running since " + java.time.LocalDateTime.now() + "\n").getBytes(StandardCharsets.UTF_8)), 0);
            ch.force(true);
            held = true;
        } finally {
            if (!held) ch.close(); // leaves the file's text as it was
        }
        AppLock lock = new AppLock(ch);
        Runtime.getRuntime().addShutdownHook(new Thread(lock::release)); // normal exit, System.exit and Ctrl+C
        return lock;
    }

    /** Opens the file so that Windows refuses to delete it while we hold it: a deleted lock would let a second copy start. */
    private static FileChannel open(File file) throws IOException {
        try {
            return FileChannel.open(file.toPath(), StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE,
                    com.sun.nio.file.ExtendedOpenOption.NOSHARE_DELETE);
        } catch (UnsupportedOperationException | LinkageError notWindows) { // or a runtime without jdk.unsupported
            return FileChannel.open(file.toPath(), StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE);
        }
    }

    /** Marks a clean exit and lets go. Safe to call twice. */
    synchronized void release() {
        if (!channel.isOpen()) return;
        try (FileChannel ch = channel) {
            ch.truncate(0);
            ch.force(true);
        } catch (IOException ignored) { } // the next start then asks for confirmation
    }

    /** Console question. Reads byte by byte so that nothing typed after the answer is swallowed. End of input means no. */
    static boolean askConsole(String path) {
        System.out.println("PenReturn did not close properly last time: the lock file " + path + " was left behind.");
        System.out.print("If no other copy is running, type YES to clear it and start: ");
        System.out.flush();
        return "yes".equalsIgnoreCase(readLine(System.in));
    }

    private static String readLine(InputStream in) {
        StringBuilder sb = new StringBuilder();
        try {
            int b;
            while ((b = in.read()) != -1 && b != '\n') sb.append((char) b);
        } catch (IOException e) {
            return "";
        }
        return sb.toString().trim();
    }
}
