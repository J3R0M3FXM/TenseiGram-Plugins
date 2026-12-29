package org.telegram.ui;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.*;
import java.util.HashMap;
import org.telegram.ui.ColdStorageIndex.StorageItem;

final class ColdStorageDestination {
    final ColdStorageIndex files = new ColdStorageIndex();
    final HashMap<StorageItem, Uri> locations = new HashMap<>();
    final ContentResolver resolver;
    final Uri tree, parent;
    interface Gate { void check() throws IOException; }
    Gate gate = () -> {};
    private InputStream input(Uri uri) throws IOException {
        InputStream stream = resolver.openInputStream(uri);
        if (stream == null) throw new IOException();
        return new FilterInputStream(stream) {
            @Override public int read() throws IOException { gate.check(); return in.read(); }
            @Override public int read(byte[] b, int off, int len) throws IOException { gate.check(); return in.read(b,off,len); }
        };
    }

    ColdStorageDestination(ContentResolver resolver, Uri tree) {
        this.resolver = resolver;
        this.tree = tree;
        parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
    }

    StorageItem scan(StorageItem source) throws Exception {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        try (Cursor rows = resolver.query(children, new String[]{Document.COLUMN_DOCUMENT_ID,
                Document.COLUMN_DISPLAY_NAME, Document.COLUMN_SIZE, Document.COLUMN_MIME_TYPE}, null, null, null)) {
            if (rows == null || rows.getExtras().getBoolean(DocumentsContract.EXTRA_LOADING)) throw new IOException();
            while (rows.moveToNext()) {
                StorageItem file = new StorageItem();
                file.name = rows.getString(1);
                if (Document.MIME_TYPE_DIR.equals(rows.getString(3))) {
                    if (source.name.equalsIgnoreCase(file.name)) throw new IOException();
                    file.folder = true;
                }
                Uri location = DocumentsContract.buildDocumentUriUsingTree(tree, rows.getString(0));
                if (!file.folder && (rows.isNull(2) || rows.getLong(2) <= 0 || rows.getLong(2) == source.size
                        || file.name.equalsIgnoreCase(source.name))) file.sha256 = hash(location);
                files.items.add(file);
                locations.put(file, location);
            }
        }
        StorageItem local = source.duplicate();
        local.path = "";
        return ColdStorageHashes.conflict(files, local);
    }

    String hash(Uri uri) throws Exception {
        return ColdStorageHashes.read(input(uri), null, null);
    }

    private Uri rename(Uri uri, String name) throws Exception {
        Uri moved = DocumentsContract.renameDocument(resolver, uri, name);
        if (moved == null) throw new IOException();
        return moved;
    }

    void save(StorageItem item, Uri source, String name, StorageItem replace) throws Exception {
        Uri old = locations.get(replace);
        if (replace != null && item.sha256.equals(replace.sha256)) {
            if (!item.sha256.equals(hash(old))) throw new IOException();
            return;
        }
        String token = java.util.UUID.randomUUID().toString();
        Uri created = DocumentsContract.createDocument(resolver, parent,
                item.mime == null || item.mime.isEmpty() ? "application/octet-stream" : item.mime,
                old == null ? name : token + "-" + name);
        if (created == null || created.equals(old)) throw new IOException();
        try {
            try (OutputStream out = resolver.openOutputStream(created, "w")) {
                if (out == null || !item.sha256.equals(ColdStorageHashes.read(
                        input(source), out, null))) throw new IOException();
            }
            if (!item.sha256.equals(hash(created))) throw new IOException();
            gate.check();
            if (old != null) {
                if (!replace.sha256.equals(hash(old))) throw new IOException();
                Uri backup = rename(old, token + ".bak");
                try {
                    rename(created, name);
                } catch (Exception failure) {
                    rename(backup, name);
                    throw failure;
                }
                created = null;
                if (!DocumentsContract.deleteDocument(resolver, backup)) throw new IOException();
            }
            created = null;
        } finally {
            if (created != null) DocumentsContract.deleteDocument(resolver, created);
        }
    }
}
