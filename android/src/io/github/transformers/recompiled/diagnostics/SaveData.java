package io.github.transformers.recompiled.diagnostics;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Import/export of the game's own save files (private storage, not reachable by file managers). */
final class SaveData {
    static final String SUFFIX = ".Transformers_SavedGame";
    private static final long MAX_BYTES = 32L * 1024 * 1024;

    private SaveData() {}

    /** Same relative location the game uses under its virtual Documents folder. */
    static File directory(File gameRoot) {
        return new File(gameRoot, "documents/ACTIVISION/Transformers");
    }

    /** Newest save file, or null when the game has not written one yet. */
    static File newest(File gameRoot) {
        File[] files = directory(gameRoot).listFiles();
        File best = null;
        if (files == null) return null;
        for (File file : files) {
            if (!file.isFile() || !file.getName().endsWith(SUFFIX)) continue;
            if (best == null || file.lastModified() > best.lastModified()) best = file;
        }
        return best;
    }

    /** Copies a PC save into the game's save folder; any existing file of that name is kept as .bak. */
    static String importSave(File gameRoot, String displayName, InputStream input) throws IOException {
        String name = displayName == null ? "" : displayName.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        if (!name.endsWith(SUFFIX) || !name.matches("[A-Za-z0-9_.\\-]+"))
            throw new IOException("Select a file named like SaveGame0" + SUFFIX);
        File dir = directory(gameRoot);
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Cannot create the save folder.");
        File temp = new File(dir, ".import.tmp");
        long total = 0;
        byte[] magic = new byte[4];
        int magicLength = 0;
        try (FileOutputStream output = new FileOutputStream(temp)) {
            byte[] buffer = new byte[16384];
            int read;
            while ((read = input.read(buffer)) > 0) {
                if (magicLength < 4) {
                    int take = Math.min(4 - magicLength, read);
                    System.arraycopy(buffer, 0, magic, magicLength, take);
                    magicLength += take;
                }
                total += read;
                if (total > MAX_BYTES) throw new IOException("The file is too large for a save.");
                output.write(buffer, 0, read);
            }
            output.getFD().sync();
        } catch (IOException error) {
            temp.delete();
            throw error;
        }
        if (total < 16 || magicLength < 4 || magic[0] != 'H' || magic[1] != 'M' || magic[2] != 'G' || magic[3] != 'R') {
            temp.delete();
            throw new IOException("This is not a Transformers: The Game save.");
        }
        // The game's reader matches names ignoring case but prefers an exact match, so an older
        // file spelled in a different case would win. Keep exactly one file: reuse the game's
        // own spelling when it exists and move every case-variant aside as .bak.
        String targetName = name;
        File[] existing = dir.listFiles();
        long newestTime = -1;
        if (existing != null) {
            for (File file : existing) {
                String fileName = file.getName();
                if (!file.isFile() || !fileName.equalsIgnoreCase(name)) continue;
                if (file.lastModified() > newestTime) { newestTime = file.lastModified(); targetName = fileName; }
            }
            for (File file : existing) {
                String fileName = file.getName();
                if (!file.isFile() || !fileName.equalsIgnoreCase(name)) continue;
                File backup = new File(dir, fileName + ".bak");
                if (backup.exists() && !backup.delete()) { temp.delete(); throw new IOException("Cannot replace the old backup."); }
                if (!file.renameTo(backup)) { temp.delete(); throw new IOException("Cannot back up the current save."); }
            }
        }
        File target = new File(dir, targetName);
        if (!temp.renameTo(target)) { temp.delete(); throw new IOException("Cannot store the save."); }
        name = targetName;
        return name;
    }

    /** Names and sizes of everything in the save folder, for the import report. */
    static String listing(File gameRoot) {
        File[] files = directory(gameRoot).listFiles();
        if (files == null || files.length == 0) return "(empty)";
        java.util.Arrays.sort(files);
        StringBuilder text = new StringBuilder();
        for (File file : files) text.append(file.getName()).append("  ").append(file.length()).append(" B\n");
        return text.toString().trim();
    }

    static void copyTo(File source, OutputStream output) throws IOException {
        try (InputStream input = new FileInputStream(source)) {
            byte[] buffer = new byte[16384];
            int read;
            while ((read = input.read(buffer)) > 0) output.write(buffer, 0, read);
            output.flush();
        }
    }
}
