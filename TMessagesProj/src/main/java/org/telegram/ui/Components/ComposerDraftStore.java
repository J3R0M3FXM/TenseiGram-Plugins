package org.telegram.ui.Components;

import java.io.*;
import java.util.*;

/** Durable, private composer records. Submission is terminal to prevent replay after a crash. */
public final class ComposerDraftStore {
  private final File root;

  public ComposerDraftStore(File root) {
    this.root = root;
    root.mkdirs();
  }

  private File dir(String id) {
    if (id == null || !id.matches("[a-f0-9]{32}"))
      throw new IllegalArgumentException("Invalid draft");
    return new File(root, id);
  }

  public synchronized String create(long owner) throws IOException {
    if (owner <= 0) throw new IOException("Sign in first");
    int active = 0;
    for (String id : list(owner))
      if ("draft".equals(read(id, owner).getProperty("state"))) active++;
    if (active >= 24) throw new IOException("Remove an old composer draft first (24 maximum)");
    String id = UUID.randomUUID().toString().replace("-", "");
    Properties p = new Properties();
    p.setProperty("owner", "" + owner);
    p.setProperty("state", "draft");
    save(id, owner, p);
    return id;
  }

  public synchronized Properties read(String id, long owner) throws IOException {
    Properties p = new Properties();
    try (InputStream in = new FileInputStream(new File(dir(id), "record"))) {
      p.load(in);
    }
    if (!Long.toString(owner).equals(p.getProperty("owner")))
      throw new IOException("Account changed");
    return p;
  }

  public synchronized void save(String id, long owner, Properties p) throws IOException {
    if (owner <= 0 || !Long.toString(owner).equals(p.getProperty("owner")))
      throw new IOException("Account changed");
    File d = dir(id);
    d.mkdirs();
    File f = new File(d, "record");
    if (f.exists() && !"draft".equals(read(id, owner).getProperty("state")))
      throw new IOException(
          "This record was already submitted. Check Telegram before creating another post.");
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    p.store(bytes, "OneGram composer");
    if (bytes.size() > 262144) throw new IOException("Draft too large");
    File tmp = new File(d, "record.tmp");
    try (FileOutputStream out = new FileOutputStream(tmp)) {
      out.write(bytes.toByteArray());
      out.getFD().sync();
    }
    if (!tmp.renameTo(f)) throw new IOException("Cannot save draft");
  }

  public synchronized long modifiedAt(String id) {
    return new File(dir(id), "record").lastModified();
  }

  public synchronized ArrayList<String> list(long owner) {
    ArrayList<String> ids = new ArrayList<>();
    File[] dirs = root.listFiles();
    if (dirs != null)
      for (File f : dirs)
        try {
          read(f.getName(), owner);
          ids.add(f.getName());
        } catch (Exception ignored) {
        }
    ids.sort(
        (a, b) ->
            Long.compare(
                new File(dir(b), "record").lastModified(),
                new File(dir(a), "record").lastModified()));
    return ids;
  }

  private long bytes(File f) {
    if (f.isFile()) return f.length();
    long n = 0;
    File[] list = f.listFiles();
    if (list != null) for (File a : list) n += bytes(a);
    return n;
  }

  public synchronized File copyMedia(String id, long owner, InputStream input, boolean video)
      throws IOException {
    Properties p = read(id, owner);
    if (!"draft".equals(p.getProperty("state"))) {
      input.close();
      throw new IOException("Draft was submitted");
    }
    File tmp = new File(dir(id), "media.tmp"),
        target = new File(dir(id), video ? "media.mp4" : "media.jpg");
    long budget = 512L * 1024 * 1024 - bytes(root), n = 0;
    try (InputStream in = input;
        FileOutputStream out = new FileOutputStream(tmp)) {
      byte[] b = new byte[65536];
      int count;
      while ((count = in.read(b)) != -1) {
        n += count;
        if (n > 128L * 1024 * 1024 || n > budget)
          throw new IOException("Composer media limit: 128 MiB per file, 512 MiB total");
        out.write(b, 0, count);
      }
      out.getFD().sync();
    } catch (IOException e) {
      tmp.delete();
      throw e;
    }
    if (n == 0) {
      tmp.delete();
      throw new IOException("Empty media");
    }
    if (!tmp.renameTo(target)) throw new IOException("Cannot save media");
    return target;
  }

  /** Immediate story uploads must never consume the media shared by Telegram chats and X. */
  public synchronized File prepareStoryCopy(String id, long owner, boolean video) throws IOException {
    Properties draft = read(id, owner);
    if (!"draft".equals(draft.getProperty("state"))) throw new IOException("Draft was submitted");
    File directory = dir(id);
    String extension = video ? ".mp4" : ".jpg";
    File source = new File(directory, "media" + extension);
    long size = source.length();
    if (!source.isFile() || size == 0 || !source.getAbsolutePath().equals(draft.getProperty("media")))
      throw new IOException("Draft attachment unavailable. Choose the photo or video again.");

    // Android can report zero usable bytes for a destination that does not exist yet.
    long available = directory.getUsableSpace();
    long required = size + 32L * 1024 * 1024;
    if (available < required) {
      long missingMiB = (required - available + 1048575L) / 1048576L;
      throw new IOException("Free at least " + missingMiB
          + " MiB to prepare My Story, then retry. Your draft is saved.");
    }
    File target = new File(directory, "story-source" + extension);
    File temporary = File.createTempFile("story-", ".tmp", directory);
    try {
      try (InputStream in = new FileInputStream(source);
          FileOutputStream out = new FileOutputStream(temporary)) {
        byte[] buffer = new byte[65536];
        int count;
        while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
        out.getFD().sync();
      }
      if (temporary.length() != size || !temporary.renameTo(target))
        throw new IOException("Could not save the story copy. Your draft is saved. Try again.");
      return target;
    } finally {
      if (temporary.exists()) temporary.delete();
    }
  }

  public synchronized void delete(String id, long owner) throws IOException {
    Properties p = read(id, owner);
    if (!"draft".equals(p.getProperty("state")))
      throw new IOException("Submitted records retain media for Telegram's upload queue");
    remove(id);
  }

  /** Only called after an explicit confirmation that all native uploads/schedules are finished. */
  public synchronized void clearSubmitted(String id, long owner) throws IOException {
    if (!read(id, owner).getProperty("state", "").startsWith("submitted"))
      throw new IOException("This is not a submitted record");
    remove(id);
  }

  private void remove(String id) {
    File d = dir(id);
    File[] files = d.listFiles();
    if (files != null) for (File f : files) f.delete();
    d.delete();
  }
}
