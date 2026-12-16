package pl.nightdev701.io;

/*

Lukas - 15:34
26.08.2023
https://github.com/NightDev701

© SunLightScorpion 2020 - 2023

*/

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import pl.nightdev701.logger.AbstractLogger;
import pl.nightdev701.logger.standard.DefaultLogger;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.LinkOption;
import java.util.HashMap;
import java.util.Map;

/**
 * string key
 */
public class ValueKey<T> {

    private static final String BASE_PATH = "key_values";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final String namespace;
    private final String key;
    AbstractLogger logger;

    /**
     * Constructor from value key class
     */
    private ValueKey(String namespace, String key, AbstractLogger logger) {
        if (namespace == null || !namespace.matches("[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("Namespace must contain only letters, digits, '-' or '_'.");
        }
        this.namespace = namespace;
        this.key = key;
        this.logger = logger;

        try {
            Path directory = Files.createDirectories(Path.of(BASE_PATH));
            logger.log("INFO", "Create data folder for value keys");
        } catch (IOException e) {
            throw new IllegalArgumentException("Unable to create value key directory.", e);
        }
    }

    /**
     * create key
     *
     * @return key value
     */
    public static <T> ValueKey<T> create(String namespace, String key, AbstractLogger logger) {
        return new ValueKey<>(namespace, key, logger);
    }

    /**
     * create key
     *
     * @return key value
     */
    public static <T> ValueKey<T> create(String namespace, String key) {
        return new ValueKey<>(namespace, key, new DefaultLogger());
    }

    /**
     * read value
     *
     * @return key value
     */
    public T getKeyValue(Class<T> type) {
        try {
            File namespaceFile = resolveNamespaceFile();
            if (!namespaceFile.exists()) {
                return null;
            }

            Map<String, Object> data = loadNamespaceData(namespaceFile);
            Object value = data.get(key);
            if (value != null) {
                return GSON.fromJson(GSON.toJson(value), type);
            }
            return null;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    /**
     * write value
     */
    public void setKeyValue(T value) {
        try {
            File namespaceFile = resolveNamespaceFile();
            Map<String, Object> data = new HashMap<>();

            if (namespaceFile.exists()) {
                data = loadNamespaceData(namespaceFile);
            }

            data.put(key, value);

            saveNamespaceData(namespaceFile, data);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void deleteKey() {
        try {
            File namespaceFile = resolveNamespaceFile();
            if (!namespaceFile.exists()) {
                System.out.println("Namespace-Datei existiert nicht.");
                return;
            }

            Map<String, Object> data = loadNamespaceData(namespaceFile);

            if (data.containsKey(key)) {
                data.remove(key);
                System.out.println("Key '" + key + "' wurde gelöscht.");
            } else {
                System.out.println("Key '" + key + "' wurde nicht gefunden.");
                return;
            }

            saveNamespaceData(namespaceFile, data);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private File resolveNamespaceFile() throws IOException {
        Path base = Files.createDirectories(Path.of(BASE_PATH)).toRealPath();
        Path namespaceFile = base.resolve(namespace + ".json").normalize();
        if (!namespaceFile.startsWith(base)) {
            throw new IOException("Namespace resolves outside the value-key directory.");
        }
        if (Files.exists(namespaceFile)) {
            Path realFile = namespaceFile.toRealPath();
            if (!realFile.startsWith(base)) {
                throw new IOException("Namespace file resolves outside the value-key directory.");
            }
            return realFile.toFile();
        }
        return namespaceFile.toFile();
    }

    private Map<String, Object> loadNamespaceData(File file) {
        try (java.nio.channels.SeekableByteChannel channel =
                 Files.newByteChannel(file.toPath(), StandardOpenOption.READ,
                             LinkOption.NOFOLLOW_LINKS);
             Reader reader = java.nio.channels.Channels.newReader(channel,
                     java.nio.charset.StandardCharsets.UTF_8)) {
            return GSON.fromJson(reader, new TypeToken<Map<String, Object>>() {
            }.getType());
        } catch (IOException e) {
            return new HashMap<>();
        }
    }

    private void saveNamespaceData(File file, Map<String, Object> data) {
        Path target = file.toPath();
        try {
            Path temp = Files.createTempFile(target.getParent(), ".value-key-", ".tmp");
            try (Writer writer = Files.newBufferedWriter(temp)) {
                GSON.toJson(data, writer);
            } catch (IOException e) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                }
                e.printStackTrace();
                return;
            }
            try {
                Files.move(temp, target,
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                try {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException moveException) {
                    e.printStackTrace();
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

}
