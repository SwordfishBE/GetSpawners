package net.getspawners;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.JsonObject;
import com.google.gson.Strictness;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class GetSpawnersConfig {
    private static final Gson GSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();

    public boolean useLuckPerms = false;
    public boolean noSilkTouchSpawners = false;
    public boolean allowEveryoneGiveCommand = false;
    public boolean allowEveryoneTypesCommand = false;
    public boolean allowEveryoneSetCommand = false;

    private static final Path CONFIG_PATH = Platform.configDirectory()
            .resolve("getspawners.json");

    public GetSpawnersConfig copy() {
        GetSpawnersConfig copy = new GetSpawnersConfig();
        copy.useLuckPerms = useLuckPerms;
        copy.noSilkTouchSpawners = noSilkTouchSpawners;
        copy.allowEveryoneGiveCommand = allowEveryoneGiveCommand;
        copy.allowEveryoneTypesCommand = allowEveryoneTypesCommand;
        copy.allowEveryoneSetCommand = allowEveryoneSetCommand;
        return copy;
    }

    public static GetSpawnersConfig load() {
        if (Files.notExists(CONFIG_PATH)) {
            GetSpawnersConfig config = new GetSpawnersConfig();
            config.save();
            return config;
        }

        try {
            String rawConfig = Files.readString(CONFIG_PATH);
            String json = stripJsonComments(rawConfig);
            JsonObject object = GSON.fromJson(json, JsonObject.class);
            if (object == null) {
                throw new JsonParseException("Expected a JSON object");
            }
            for (String key : java.util.List.of("useLuckPerms", "noSilkTouchSpawners", "allowEveryoneGiveCommand",
                    "allowEveryoneTypesCommand", "allowEveryoneSetCommand")) {
                var value = object.get(key);
                if (value != null && (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean())) {
                    throw new JsonParseException("Expected a boolean for " + key);
                }
            }
            return GSON.fromJson(object, GetSpawnersConfig.class);
        } catch (JsonParseException | IOException exception) {
            throw new IllegalStateException("[GetSpawners] Failed to load " + CONFIG_PATH + "; the file was not changed.", exception);
        }
    }

    public void save() {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.writeString(CONFIG_PATH, toCommentedJson(this));
        } catch (IOException exception) {
            throw new RuntimeException("[GetSpawners] Failed to save config", exception);
        }
    }

    private static String toCommentedJson(GetSpawnersConfig config) {
        StringBuilder builder = new StringBuilder();
        builder.append("{\n");
        appendComment(builder, "When true, GetSpawners checks LuckPerms permission nodes if LuckPerms is installed.");
        appendComment(builder, "If false, GetSpawners uses the config-based behavior instead.");
        appendProperty(builder, "useLuckPerms", config.useLuckPerms, true);

        appendComment(builder, "When true, everyone can bypass the Silk Touch requirement and still collect spawners.");
        appendComment(builder, "When false, mining a spawner without Silk Touch uses normal vanilla behavior.");
        appendProperty(builder, "noSilkTouchSpawners", config.noSilkTouchSpawners, true);

        appendComment(builder, "When true and LuckPerms is disabled or unavailable, everyone can use /gs give.");
        appendComment(builder, "When false, /gs give stays OP-only in config mode.");
        appendProperty(builder, "allowEveryoneGiveCommand", config.allowEveryoneGiveCommand, true);

        appendComment(builder, "When true and LuckPerms is disabled or unavailable, everyone can use /gs types.");
        appendComment(builder, "When false, /gs types stays OP-only in config mode.");
        appendProperty(builder, "allowEveryoneTypesCommand", config.allowEveryoneTypesCommand, true);

        appendComment(builder, "When true and LuckPerms is disabled or unavailable, everyone can use /gs set.");
        appendComment(builder, "When false, /gs set stays OP-only in config mode.");
        appendProperty(builder, "allowEveryoneSetCommand", config.allowEveryoneSetCommand, false);
        builder.append("}\n");
        return builder.toString();
    }

    private static void appendComment(StringBuilder builder, String comment) {
        builder.append("  // ").append(comment).append('\n');
    }

    private static void appendProperty(StringBuilder builder, String key, boolean value, boolean trailingComma) {
        builder.append("  \"").append(key).append("\": ").append(value);
        if (trailingComma) {
            builder.append(',');
        }
        builder.append('\n').append('\n');
    }

    private static String stripJsonComments(String input) {
        StringBuilder builder = new StringBuilder(input.length());
        boolean inString = false;
        boolean escaping = false;
        boolean inLineComment = false;
        boolean inBlockComment = false;

        for (int index = 0; index < input.length(); index++) {
            char current = input.charAt(index);
            char next = index + 1 < input.length() ? input.charAt(index + 1) : '\0';

            if (inLineComment) {
                if (current == '\n' || current == '\r') {
                    inLineComment = false;
                    builder.append(current);
                }
                continue;
            }

            if (inBlockComment) {
                if (current == '*' && next == '/') {
                    inBlockComment = false;
                    index++;
                }
                continue;
            }

            if (inString) {
                builder.append(current);
                if (escaping) {
                    escaping = false;
                } else if (current == '\\') {
                    escaping = true;
                } else if (current == '"') {
                    inString = false;
                }
                continue;
            }

            if (current == '"') {
                inString = true;
                builder.append(current);
                continue;
            }

            if (current == '/' && next == '/') {
                inLineComment = true;
                index++;
                continue;
            }

            if (current == '/' && next == '*') {
                inBlockComment = true;
                index++;
                continue;
            }

            builder.append(current);
        }

        if (inBlockComment) {
            throw new JsonParseException("Unterminated block comment");
        }
        return builder.toString();
    }
}
