package com.slate.coach;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;

public class CoachAnalytics {
    private static final CoachAnalytics INSTANCE = new CoachAnalytics();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final File analyticsFile;

    public int totalMatches = 0;
    public int totalWins = 0;
    public int totalGoodDecisions = 0;
    public int totalBedsBroken = 0;
    public int sessionGoodDecisions = 0;
    public int sessionMatches = 0;

    private CoachAnalytics() {
        File dir = FabricLoader.getInstance().getConfigDir().resolve("slate").toFile();
        this.analyticsFile = new File(dir, "coach_analytics.json");
    }

    public static CoachAnalytics get() {
        return INSTANCE;
    }

    public void init() {
        load();
    }

    public void recordGoodDecision() {
        totalGoodDecisions++;
        sessionGoodDecisions++;
        save();
    }

    public void recordMatchEnd(boolean won, int bedsBroken) {
        totalMatches++;
        sessionMatches++;
        if (won) totalWins++;
        totalBedsBroken += Math.max(0, bedsBroken);
        save();
    }

    public int getWinRatePct() {
        if (totalMatches <= 0) return 0;
        return Math.round((totalWins * 100.0F) / totalMatches);
    }

    public void save() {
        File parent = analyticsFile.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();

        JsonObject o = new JsonObject();
        o.addProperty("totalMatches", totalMatches);
        o.addProperty("totalWins", totalWins);
        o.addProperty("totalGoodDecisions", totalGoodDecisions);
        o.addProperty("totalBedsBroken", totalBedsBroken);

        try (Writer w = new OutputStreamWriter(new FileOutputStream(analyticsFile), StandardCharsets.UTF_8)) {
            GSON.toJson(o, w);
        } catch (Throwable ignored) {}
    }

    public void load() {
        if (!analyticsFile.exists()) return;
        try (Reader r = new InputStreamReader(new FileInputStream(analyticsFile), StandardCharsets.UTF_8)) {
            JsonObject o = GSON.fromJson(r, JsonObject.class);
            if (o == null) return;
            if (o.has("totalMatches")) totalMatches = o.get("totalMatches").getAsInt();
            if (o.has("totalWins")) totalWins = o.get("totalWins").getAsInt();
            if (o.has("totalGoodDecisions")) totalGoodDecisions = o.get("totalGoodDecisions").getAsInt();
            if (o.has("totalBedsBroken")) totalBedsBroken = o.get("totalBedsBroken").getAsInt();
        } catch (Throwable ignored) {}
    }
}
