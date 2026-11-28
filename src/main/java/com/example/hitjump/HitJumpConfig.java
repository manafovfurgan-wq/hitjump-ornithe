package com.example.hitjump;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.lwjgl.input.Keyboard;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class HitJumpConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final File CONFIG_FILE = FabricLoader.getInstance()
            .getConfigDir()
            .resolve("hitjump.json")
            .toFile();

    private static HitJumpConfig instance = new HitJumpConfig();

    public static class ParodyLine {
        public String text;
        public boolean enabled;

        public ParodyLine() {
            this.text = "";
            this.enabled = true;
        }

        public ParodyLine(String text, boolean enabled) {
            this.text = text;
            this.enabled = enabled;
        }
    }

    // Combat: HitJump
    public boolean enabled = true;
    public boolean hitJumpPlayersOnly = true;
    public int jumpFrequency = 100;
    public int latencyTicks = 0;

    // Combat: NoHitDelay
    public boolean noHitDelayEnabled = true;
    public int hitDelayTicks = 0;

    // Movement: NoJumpDelay
    public boolean noJumpDelayEnabled = true;
    public int jumpDelayTicks = 0;

    // Movement: Toggle Sprint & QoL
    public boolean toggleSprintEnabled = true;
    public boolean toggleSprintActive = true;
    public int toggleSprintKeyCode = Keyboard.KEY_G;
    public boolean keepMovingAfterGuiEnabled = true;
    public boolean noScrollEnabled = false;

    // Movement: NoSlow
    public boolean noSlowEnabled = false;
    public boolean noSlowItems = true;
    public boolean noSlowCobwebs = true;
    public boolean noSlowSoulSand = true;

    // Building: GodPlace (-98 = Middle Mouse / Button 3)
    public boolean godPlaceEnabled = true;
    public int godPlaceMode = 0; // 0 = Regular, 1 = Face-Lock (Straight Line)
    public int godPlaceDelayTicks = 0;
    public int godPlaceKeyCode = -98;
    public boolean godPlaceLockIndicator = true;

    // Visuals: Hitboxes, See Through Walls, Invis Color, Eye Line
    public boolean wallHitboxesEnabled = true;
    public boolean hitboxThroughWalls = true;
    public boolean hitboxEyeLineEnabled = true;
    public int hitboxTargetMode = 0; // 0 = Players & Mobs, 1 = Players Only, 2 = All Entities
    public int hitboxRange = 64;

    // Visuals: Hitbox Animations (9 styles + Opacity + Ease-In ms)
    public boolean hitboxAnimEnabled = false;
    public int hitboxAnimStyle = 0; // 0..8
    public int hitboxAnimColor = 0x55D4FF;
    public int hitboxAnimOpacity = 95;
    public boolean hitboxAnimChroma = true;
    public int hitboxAnimSpeed = 100;
    public int hitboxAnimRadiusPad = 8;
    public int hitboxAnimLineWidth = 22;
    public boolean hitboxAnimFadeIn = true;
    public int hitboxAnimEaseInMs = 220;
    public boolean hitboxAnimShowSelf = false;

    public boolean invisHitboxEnabled = true;
    public int invisHitboxColor = 0xFF2626;

    // Visuals: Custom Block Outline & Block Overlay
    public boolean blockOutlineEnabled = true;
    public boolean blockOutlineFullBlock = false;
    public int blockOutlineWidth = 20;
    public int blockOutlineColor = 0xFFFFFF;
    public int blockOutlineOpacity = 85;

    public boolean blockOverlayEnabled = false;
    public boolean blockOverlayFaceOnly = true;
    public int blockOverlayBlendMode = 0; // 0 = Normal, 1 = Additive, 2 = Invert
    public int blockOverlayColor = 0xFFFFFF;
    public int blockOverlayOpacity = 30;

    // Visuals: Particle Optimizer (Sharpness & Crits + Always Show)
    public boolean particleOptEnabled = false;
    public int critParticleAmount = 100;
    public int critParticleScale = 100;
    public boolean critAlwaysShow = false;
    public int sharpParticleAmount = 100;
    public int sharpParticleScale = 100;
    public boolean sharpAlwaysShow = false;

    // Visuals: Time Changer & Weather Changer (includes Snow)
    public boolean timeChangerEnabled = false;
    public int customTimeTicks = 6000;
    public int weatherMode = 0; // 0=Server, 1=Clear, 2=Rain, 3=Thunder, 4=Snow

    // Visuals: Companion Pets
    public boolean petBunnyEnabled = false;
    public int petBunnyScale = 100;
    public boolean petDragonEnabled = false;
    public int petDragonScale = 100;
    public boolean petsShowFirstPerson = true;

    // Visuals: Bow Trajectory & Arrow Trails
    public boolean bowTrajectoryEnabled = true;
    public boolean bowTrailsEnabled = true;
    public int bowTrailColor = 0x55D4FF;
    public boolean bowTrailChroma = true;
    public int bowTrailOpacity = 85;
    public int bowTrailLength = 24;

    // Visuals: Teammate Locator Icon (Through Blocks)
    public boolean teamLocatorEnabled = true;
    public int teamLocatorSize = 100;
    public boolean teamLocatorShowDist = true;

    // Visuals: Night Vision / Fullbright
    public boolean nightVisionEnabled = false;

    // Visuals: Nametags, Standalone Distance, Enchants, TNT, Hit Color, Inventory, Parallax
    public boolean wallNametagsEnabled = true;
    public boolean overrideVanillaNametags = true;
    public int nametagTargetMode = 1; // 0 = Players & Mobs, 1 = Players Only, 2 = All Entities
    public boolean nametagIgnoreHolograms = true;
    public int nametagRange = 128;
    public int nametagBgColor = 0x000000;
    public int nametagBgOpacity = 35;

    public boolean showDistanceTag = true;
    public int distanceRange = 128;
    public int distanceOffsetY = 0;
    public boolean distanceUnitBlocks = false;

    public boolean armorEnchantInfoEnabled = true;
    public boolean enchantShowWeapon = true;
    public int enchantRange = 48;
    public int enchantOffsetY = 0;

    public boolean tntTimerEnabled = true;

    public boolean customHitColorEnabled = false;
    public int customHitColor = 0xFFFFFF;
    public int customHitOpacity = 45;

    public boolean centerInventoryEnabled = true;
    public boolean parallaxFixEnabled = true;

    // Universal Glow Engine (HUD & 3D World)
    public boolean hudGlowEnabled = false;
    public int hudGlowStrength = 3; // 1..5
    public int hudGlowOpacity = 45; // 0..100
    public boolean worldGlowEnabled = false;
    public int worldGlowStrength = 3; // 1..5
    public int worldGlowOpacity = 45; // 0..100

    // Animations: 1.7 & Viewmodel
    public boolean noSwapDipEnabled = true;
    public boolean blockhitAnimEnabled = true;
    public boolean smoothSneakEnabled = true;
    public boolean headFixEnabled = true;

    // HUD: Parody Corner List
    public boolean parodyHudEnabled = true;
    public int parodyCorner = 1;
    public boolean parodySortByWidth = true;
    public int parodyOffsetX = 6;
    public int parodyOffsetY = 6;
    public int parodyScale = 100;
    public int parodyTextColor = 0xFFFFFF;
    public boolean parodyTextShadow = true;
    public boolean parodyShowHeader = true;
    public String parodyHeaderText = "Skill Issue+";
    public boolean parodyShowBackground = true;
    public int parodyBgOpacity = 35;
    public boolean parodyChromaWave = false;
    public List<ParodyLine> parodyLines = createDefaultParodyLines();

    // HUD: FPS
    public boolean fpsHudEnabled = true;
    public int fpsX = 6;
    public int fpsY = 126;
    public int fpsScale = 100;
    public int fpsColor = 0xFFFFFF;
    public boolean fpsChroma = false;
    public int fpsBgColor = 0x000000;
    public int fpsBgOpacity = 40;

    // HUD: CPS
    public boolean cpsHudEnabled = true;
    public int cpsMode = 0;
    public int cpsX = 6;
    public int cpsY = 144;
    public int cpsScale = 100;
    public int cpsColor = 0xFFFFFF;
    public boolean cpsChroma = false;
    public int cpsBgColor = 0x000000;
    public int cpsBgOpacity = 40;

    // HUD: Modular Keystrokes
    public boolean keystrokesEnabled = true;
    public boolean keystrokesShowWasd = true;
    public boolean keystrokesShowMouse = true;
    public boolean keystrokesShowCps = true;
    public boolean keystrokesShowSpace = true;
    public boolean keystrokesSplitPieces = false;
    public int keystrokesX = 6;
    public int keystrokesY = 164;
    public int keystrokesMouseX = 6;
    public int keystrokesMouseY = 208;
    public int keystrokesSpaceX = 6;
    public int keystrokesSpaceY = 228;
    public int keystrokesScale = 100;
    public int keystrokesColor = 0xFFFFFF;
    public boolean keystrokesChroma = false;
    public int keystrokesBgColor = 0x000000;
    public int keystrokesBgOpacity = 45;

    // HUD: Customizable Potion Effects HUD
    public boolean potionHudEnabled = true;
    public int potionHudX = 6;
    public int potionHudY = 82;
    public int potionHudScale = 100;
    public int potionHudColor = 0xFFFFFF;
    public boolean potionHudChroma = false;
    public int potionHudBgColor = 0x000000;
    public int potionHudBgOpacity = 40;
    public boolean potionHudRightAlign = false;
    public boolean potionHudLowTimeBlink = true;
    public boolean potionHudHideInfinite = false;

    // HUD: Bedrock Mini-Player (Paper Doll)
    public boolean paperDollEnabled = true;
    public boolean paperDollDynamic = true;
    public int paperDollX = 28;
    public int paperDollY = 18;
    public int paperDollScale = 100;

    // HUD: Clever Coach (5 Independent Draggable Boxes + Shared Theme)
    public boolean bedwarsTipsEnabled = true; // Master Coach HUD switch
    public boolean bedwarsTipsDemo = false;
    public int bedwarsTipsX = 6;
    public int bedwarsTipsY = 258;
    public int bedwarsTipsScale = 90;
    public int bedwarsTipsColor = 0xFFFFFF;
    public boolean bedwarsTipsChroma = false;
    public int bedwarsTipsBgColor = 0x000000;
    public int bedwarsTipsBgOpacity = 45;

    public boolean coachTimersEnabled = true;
    public int coachTimersX = -1; // -1 = centered top
    public int coachTimersY = 6;
    public int coachTimersScale = 95;

    public boolean coachMicroEnabled = true;
    public int coachMicroX = 6;
    public int coachMicroY = 252;
    public int coachMicroScale = 95;

    public boolean coachMacroEnabled = true;
    public int coachMacroX = 6;
    public int coachMacroY = 284;
    public int coachMacroScale = 90;

    public boolean coachNeglectEnabled = true;
    public int coachNeglectX = -1; // -1 = centered upper
    public int coachNeglectY = 24;
    public int coachNeglectScale = 90;

    public boolean coachExplainEnabled = true;
    public int coachExplainX = -1; // -1 = centered lower-upper
    public int coachExplainY = 48;
    public int coachExplainScale = 90;

    // Clever Coach Settings (Voice, Playstyle, Intelligence, Phase Economy, Neglect Guard)
    public int coachPlaystyle = 1; // 0=Passive, 1=Passive-Aggressive, 2=Aggressive
    public int coachPersonality = 1; // 0=Calm, 1=Witty, 2=Direct
    public int coachCommentaryLevel = 3; // 1..5
    public int coachOrLevel = 1; // 0..3
    public int coachMasteryMode = 0; // 0=Apprentice, 1=Challenger, 2=Silent Shadow
    public int coachQueueMode = 0; // 0=Auto, 1=1s/2s, 2=3s/4s, 3=4v4/Ranked
    public boolean coachStrictSafeMode = false;
    public boolean coachCombatQuiet = true;
    public int coachCooldownSec = 4;
    public int coachExplainKeyCode = Keyboard.KEY_V;
    public boolean coachAudioCues = false;
    public boolean coachDeathAutopsy = true;
    public int coachPostReviewMode = 2; // 0=Off, 1=Summary, 2=Detailed, 3=Full
    public boolean coachNeglectHotbarHighlight = true;
    public int coachNeglectIntensity = 3; // 1..5

    // Clever Coach — Focus Arrows (Crosshair-Anchored HUD Navigator)
    public boolean focusArrowsEnabled = true;
    public int focusArrowsPreset = 1; // 0=Competitive, 1=Balanced, 2=Informative, 3=Max Awareness, 4=Custom
    public int focusArrowsMode = 1; // 0=Single, 1=Multi, 2=Priority
    public int focusArrowsMaxCount = 2; // 1..6
    public int focusArrowsOffsetX = 0;
    public int focusArrowsOffsetY = 0;
    public int focusArrowsRadius = 22;
    public int focusArrowsSpacing = 14;
    public int focusArrowsStyle = 0; // 0=Chevron, 1=Pointer, 2=Triangle
    public int focusArrowsSize = 100; // 50..200
    public int focusArrowsThickness = 18; // 10..40
    public int focusArrowsColorMode = 1; // 0=Global, 1=Per-Module, 2=Per-Priority
    public int focusArrowsColor = 0x55D4FF;
    public boolean focusArrowsOutline = true;
    public int focusArrowsOutlineColor = 0x0A0C12;
    public int focusArrowsBaseOpacity = 78;
    public int focusArrowsCombatOpacity = 40;
    public boolean focusArrowsFadeIn = true;
    public int focusArrowsFadeInMs = 180;
    public boolean focusArrowsFadeOut = true;
    public int focusArrowsFadeOutMs = 350;
    public boolean focusArrowsPulse = true;
    public int focusArrowsPulseMs = 1400;
    public boolean focusArrowsSmoothRotate = true;
    public boolean focusArrowsShowCount = true;
    public boolean focusArrowsShowLabels = false;
    public boolean focusArrowsUrgencyRing = true;
    public boolean focusArrowsCombatHideNormal = true;
    public boolean focusArrowsCombatKeepCritical = true;
    public boolean focusArrowsCombatNoPulse = true;
    public boolean focusArrowsDemoPreview = false;
    public int focusArrowsNextKey = Keyboard.KEY_RBRACKET;
    public int focusArrowsAckKey = Keyboard.KEY_LBRACKET;
    public int focusArrowsToggleKey = 0;

    // HUD: Custom Scoreboard (Sidebar)
    public boolean scoreboardHudEnabled = false;
    public boolean scoreboardHideNumbers = true;
    public int scoreboardX = -1;
    public int scoreboardY = 120;
    public int scoreboardScale = 100;
    public int scoreboardColor = 0xFFFFFF;
    public boolean scoreboardChroma = false;
    public int scoreboardBgColor = 0x000000;
    public int scoreboardBgOpacity = 40;

    // HUD: Custom Chat Box
    public boolean chatHudEnabled = false;
    public int chatHudX = 6;
    public int chatHudY = -1;
    public int chatHudScale = 100;
    public int chatHudColor = 0xFFFFFF;
    public boolean chatHudChroma = false;
    public int chatHudBgColor = 0x000000;
    public int chatHudBgOpacity = 25;
    public int chatHudMaxLines = 8;

    // HUD: Custom Tab Overlay
    public boolean tabHudEnabled = false;
    public int tabHudX = -1;
    public int tabHudY = 14;
    public int tabHudScale = 100;
    public int tabHudColor = 0xFFFFFF;
    public boolean tabHudChroma = false;
    public int tabHudBgColor = 0x000000;
    public int tabHudBgOpacity = 50;

    // Audio: Sound Mixer
    public boolean soundMixerEnabled = true;
    public boolean soundHitEnabled = true; public boolean soundHitMuted = false; public int soundHitVolume = 100; public int soundHitPitch = 100;
    public boolean soundExplosionEnabled = true; public boolean soundExplosionMuted = false; public int soundExplosionVolume = 100; public int soundExplosionPitch = 100;
    public boolean soundLightningEnabled = true; public boolean soundLightningMuted = false; public int soundLightningVolume = 100; public int soundLightningPitch = 100;
    public boolean soundRainEnabled = false; public boolean soundRainMuted = false; public int soundRainVolume = 100; public int soundRainPitch = 100;
    public boolean soundPortalEnabled = false; public boolean soundPortalMuted = false; public int soundPortalVolume = 100; public int soundPortalPitch = 100;
    public boolean soundGhastEnabled = false; public boolean soundGhastMuted = false; public int soundGhastVolume = 100; public int soundGhastPitch = 100;

    // Settings: Privacy (100% Local Nicker) & Menu Protection
    public boolean nickSpooferEnabled = false;
    public String spoofedNick = "WashedPlayer";
    public boolean nickWordBoundaryGuard = true;
    public boolean hideOtherPlayers = false;

    public boolean rememberMenuPosition = true;
    public int menuKeyCode = Keyboard.KEY_H;
    public int menuTriggerMode = 0;
    public int menuModifierKey = Keyboard.KEY_LCONTROL;

    public static List<ParodyLine> createDefaultParodyLines() {
        List<ParodyLine> list = new ArrayList<ParodyLine>();
        list.add(new ParodyLine("SkillToggled", true));
        list.add(new ParodyLine("WorseHitreg", true));
        list.add(new ParodyLine("UnsafeWalk", true));
        list.add(new ParodyLine("RealLag", true));
        list.add(new ParodyLine("SlowPlace Blatant", true));
        list.add(new ParodyLine("Scaffold ChaCha Mode", true));
        return list;
    }

    public static HitJumpConfig getInstance() {
        return instance;
    }

    public static void load() {
        if (!CONFIG_FILE.exists()) {
            save();
            return;
        }
        try (Reader reader = new InputStreamReader(new FileInputStream(CONFIG_FILE), StandardCharsets.UTF_8)) {
            HitJumpConfig loaded = GSON.fromJson(reader, HitJumpConfig.class);
            if (loaded != null) {
                loaded.clampValues();
                instance = loaded;
            }
        } catch (Exception e) {
            e.printStackTrace();
            instance = new HitJumpConfig();
        }
    }

    public static void save() {
        instance.clampValues();
        File parent = CONFIG_FILE.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        try (Writer writer = new OutputStreamWriter(new FileOutputStream(CONFIG_FILE), StandardCharsets.UTF_8)) {
            GSON.toJson(instance, writer);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void applyFocusArrowsPreset(int preset) {
        this.focusArrowsPreset = clamp(preset, 0, 4);
        if (preset == 0) {
            // Competitive
            this.focusArrowsMode = 0;
            this.focusArrowsMaxCount = 1;
            this.focusArrowsSize = 75;
            this.focusArrowsBaseOpacity = 90;
            this.focusArrowsCombatOpacity = 50;
            this.focusArrowsPulse = false;
            this.focusArrowsFadeInMs = 100;
            this.focusArrowsFadeOutMs = 180;
            this.focusArrowsShowCount = false;
            this.focusArrowsShowLabels = false;
            this.focusArrowsCombatHideNormal = true;
            this.focusArrowsCombatKeepCritical = true;
            this.focusArrowsCombatNoPulse = true;
        } else if (preset == 1) {
            // Balanced
            this.focusArrowsMode = 1;
            this.focusArrowsMaxCount = 2;
            this.focusArrowsSize = 100;
            this.focusArrowsBaseOpacity = 78;
            this.focusArrowsCombatOpacity = 40;
            this.focusArrowsPulse = true;
            this.focusArrowsFadeInMs = 180;
            this.focusArrowsFadeOutMs = 350;
            this.focusArrowsShowCount = true;
            this.focusArrowsShowLabels = false;
            this.focusArrowsCombatHideNormal = true;
            this.focusArrowsCombatKeepCritical = true;
            this.focusArrowsCombatNoPulse = true;
        } else if (preset == 2) {
            // Informative
            this.focusArrowsMode = 1;
            this.focusArrowsMaxCount = 3;
            this.focusArrowsSize = 115;
            this.focusArrowsBaseOpacity = 88;
            this.focusArrowsCombatOpacity = 50;
            this.focusArrowsPulse = true;
            this.focusArrowsFadeInMs = 200;
            this.focusArrowsFadeOutMs = 450;
            this.focusArrowsShowCount = true;
            this.focusArrowsShowLabels = true;
            this.focusArrowsCombatHideNormal = true;
            this.focusArrowsCombatKeepCritical = true;
            this.focusArrowsCombatNoPulse = true;
        } else if (preset == 3) {
            // Maximum Awareness
            this.focusArrowsMode = 2;
            this.focusArrowsMaxCount = 5;
            this.focusArrowsSize = 120;
            this.focusArrowsBaseOpacity = 95;
            this.focusArrowsCombatOpacity = 60;
            this.focusArrowsPulse = true;
            this.focusArrowsFadeInMs = 160;
            this.focusArrowsFadeOutMs = 500;
            this.focusArrowsShowCount = true;
            this.focusArrowsShowLabels = true;
            this.focusArrowsUrgencyRing = true;
            this.focusArrowsCombatHideNormal = false;
            this.focusArrowsCombatKeepCritical = true;
            this.focusArrowsCombatNoPulse = true;
        }
        clampValues();
    }

    public void resetDefaults() {
        HitJumpConfig fresh = new HitJumpConfig();
        this.enabled = fresh.enabled; this.hitJumpPlayersOnly = fresh.hitJumpPlayersOnly;
        this.jumpFrequency = fresh.jumpFrequency; this.latencyTicks = fresh.latencyTicks;
        this.noHitDelayEnabled = fresh.noHitDelayEnabled; this.hitDelayTicks = fresh.hitDelayTicks;
        this.noJumpDelayEnabled = fresh.noJumpDelayEnabled; this.jumpDelayTicks = fresh.jumpDelayTicks;
        this.toggleSprintEnabled = fresh.toggleSprintEnabled; this.toggleSprintActive = fresh.toggleSprintActive;
        this.toggleSprintKeyCode = fresh.toggleSprintKeyCode; this.keepMovingAfterGuiEnabled = fresh.keepMovingAfterGuiEnabled;
        this.noScrollEnabled = fresh.noScrollEnabled;
        this.noSlowEnabled = fresh.noSlowEnabled; this.noSlowItems = fresh.noSlowItems;
        this.noSlowCobwebs = fresh.noSlowCobwebs; this.noSlowSoulSand = fresh.noSlowSoulSand;

        this.godPlaceEnabled = fresh.godPlaceEnabled; this.godPlaceMode = fresh.godPlaceMode;
        this.godPlaceDelayTicks = fresh.godPlaceDelayTicks; this.godPlaceKeyCode = fresh.godPlaceKeyCode;
        this.godPlaceLockIndicator = fresh.godPlaceLockIndicator;

        this.wallHitboxesEnabled = fresh.wallHitboxesEnabled; this.hitboxThroughWalls = fresh.hitboxThroughWalls;
        this.hitboxEyeLineEnabled = fresh.hitboxEyeLineEnabled; this.hitboxTargetMode = fresh.hitboxTargetMode;
        this.hitboxRange = fresh.hitboxRange;

        this.hitboxAnimEnabled = fresh.hitboxAnimEnabled; this.hitboxAnimStyle = fresh.hitboxAnimStyle;
        this.hitboxAnimColor = fresh.hitboxAnimColor; this.hitboxAnimOpacity = fresh.hitboxAnimOpacity;
        this.hitboxAnimChroma = fresh.hitboxAnimChroma; this.hitboxAnimSpeed = fresh.hitboxAnimSpeed;
        this.hitboxAnimRadiusPad = fresh.hitboxAnimRadiusPad; this.hitboxAnimLineWidth = fresh.hitboxAnimLineWidth;
        this.hitboxAnimFadeIn = fresh.hitboxAnimFadeIn; this.hitboxAnimEaseInMs = fresh.hitboxAnimEaseInMs;
        this.hitboxAnimShowSelf = fresh.hitboxAnimShowSelf;

        this.invisHitboxEnabled = fresh.invisHitboxEnabled; this.invisHitboxColor = fresh.invisHitboxColor;
        this.blockOutlineEnabled = fresh.blockOutlineEnabled; this.blockOutlineFullBlock = fresh.blockOutlineFullBlock;
        this.blockOutlineWidth = fresh.blockOutlineWidth; this.blockOutlineColor = fresh.blockOutlineColor;
        this.blockOutlineOpacity = fresh.blockOutlineOpacity;
        this.blockOverlayEnabled = fresh.blockOverlayEnabled; this.blockOverlayFaceOnly = fresh.blockOverlayFaceOnly;
        this.blockOverlayBlendMode = fresh.blockOverlayBlendMode; this.blockOverlayColor = fresh.blockOverlayColor;
        this.blockOverlayOpacity = fresh.blockOverlayOpacity;

        this.particleOptEnabled = fresh.particleOptEnabled;
        this.critParticleAmount = fresh.critParticleAmount; this.critParticleScale = fresh.critParticleScale;
        this.critAlwaysShow = fresh.critAlwaysShow;
        this.sharpParticleAmount = fresh.sharpParticleAmount; this.sharpParticleScale = fresh.sharpParticleScale;
        this.sharpAlwaysShow = fresh.sharpAlwaysShow;

        this.timeChangerEnabled = fresh.timeChangerEnabled; this.customTimeTicks = fresh.customTimeTicks;
        this.weatherMode = fresh.weatherMode;

        this.petBunnyEnabled = fresh.petBunnyEnabled; this.petBunnyScale = fresh.petBunnyScale;
        this.petDragonEnabled = fresh.petDragonEnabled; this.petDragonScale = fresh.petDragonScale;
        this.petsShowFirstPerson = fresh.petsShowFirstPerson;

        this.bowTrajectoryEnabled = fresh.bowTrajectoryEnabled; this.bowTrailsEnabled = fresh.bowTrailsEnabled;
        this.bowTrailColor = fresh.bowTrailColor; this.bowTrailChroma = fresh.bowTrailChroma;
        this.bowTrailOpacity = fresh.bowTrailOpacity; this.bowTrailLength = fresh.bowTrailLength;

        this.teamLocatorEnabled = fresh.teamLocatorEnabled; this.teamLocatorSize = fresh.teamLocatorSize;
        this.teamLocatorShowDist = fresh.teamLocatorShowDist;

        this.nightVisionEnabled = fresh.nightVisionEnabled;
        this.wallNametagsEnabled = fresh.wallNametagsEnabled; this.overrideVanillaNametags = fresh.overrideVanillaNametags;
        this.nametagTargetMode = fresh.nametagTargetMode; this.nametagIgnoreHolograms = fresh.nametagIgnoreHolograms;
        this.nametagRange = fresh.nametagRange; this.nametagBgColor = fresh.nametagBgColor;
        this.nametagBgOpacity = fresh.nametagBgOpacity;
        this.showDistanceTag = fresh.showDistanceTag; this.distanceRange = fresh.distanceRange;
        this.distanceOffsetY = fresh.distanceOffsetY; this.distanceUnitBlocks = fresh.distanceUnitBlocks;
        this.armorEnchantInfoEnabled = fresh.armorEnchantInfoEnabled; this.enchantShowWeapon = fresh.enchantShowWeapon;
        this.enchantRange = fresh.enchantRange; this.enchantOffsetY = fresh.enchantOffsetY;
        this.tntTimerEnabled = fresh.tntTimerEnabled;
        this.customHitColorEnabled = fresh.customHitColorEnabled; this.customHitColor = fresh.customHitColor;
        this.customHitOpacity = fresh.customHitOpacity;
        this.centerInventoryEnabled = fresh.centerInventoryEnabled; this.parallaxFixEnabled = fresh.parallaxFixEnabled;

        this.hudGlowEnabled = fresh.hudGlowEnabled; this.hudGlowStrength = fresh.hudGlowStrength;
        this.hudGlowOpacity = fresh.hudGlowOpacity; this.worldGlowEnabled = fresh.worldGlowEnabled;
        this.worldGlowStrength = fresh.worldGlowStrength; this.worldGlowOpacity = fresh.worldGlowOpacity;

        this.noSwapDipEnabled = fresh.noSwapDipEnabled; this.blockhitAnimEnabled = fresh.blockhitAnimEnabled;
        this.smoothSneakEnabled = fresh.smoothSneakEnabled; this.headFixEnabled = fresh.headFixEnabled;

        this.parodyHudEnabled = fresh.parodyHudEnabled; this.parodyCorner = fresh.parodyCorner;
        this.parodySortByWidth = fresh.parodySortByWidth; this.parodyOffsetX = fresh.parodyOffsetX;
        this.parodyOffsetY = fresh.parodyOffsetY; this.parodyScale = fresh.parodyScale;
        this.parodyTextColor = fresh.parodyTextColor; this.parodyTextShadow = fresh.parodyTextShadow;
        this.parodyShowHeader = fresh.parodyShowHeader; this.parodyHeaderText = fresh.parodyHeaderText;
        this.parodyShowBackground = fresh.parodyShowBackground; this.parodyBgOpacity = fresh.parodyBgOpacity;
        this.parodyChromaWave = fresh.parodyChromaWave; this.parodyLines = createDefaultParodyLines();

        this.fpsHudEnabled = fresh.fpsHudEnabled; this.fpsX = fresh.fpsX; this.fpsY = fresh.fpsY;
        this.fpsScale = fresh.fpsScale; this.fpsColor = fresh.fpsColor; this.fpsChroma = fresh.fpsChroma;
        this.fpsBgColor = fresh.fpsBgColor; this.fpsBgOpacity = fresh.fpsBgOpacity;

        this.cpsHudEnabled = fresh.cpsHudEnabled; this.cpsMode = fresh.cpsMode; this.cpsX = fresh.cpsX;
        this.cpsY = fresh.cpsY; this.cpsScale = fresh.cpsScale; this.cpsColor = fresh.cpsColor;
        this.cpsChroma = fresh.cpsChroma; this.cpsBgColor = fresh.cpsBgColor; this.cpsBgOpacity = fresh.cpsBgOpacity;

        this.keystrokesEnabled = fresh.keystrokesEnabled; this.keystrokesShowWasd = fresh.keystrokesShowWasd;
        this.keystrokesShowMouse = fresh.keystrokesShowMouse; this.keystrokesShowCps = fresh.keystrokesShowCps;
        this.keystrokesShowSpace = fresh.keystrokesShowSpace; this.keystrokesSplitPieces = fresh.keystrokesSplitPieces;
        this.keystrokesX = fresh.keystrokesX; this.keystrokesY = fresh.keystrokesY;
        this.keystrokesMouseX = fresh.keystrokesMouseX; this.keystrokesMouseY = fresh.keystrokesMouseY;
        this.keystrokesSpaceX = fresh.keystrokesSpaceX; this.keystrokesSpaceY = fresh.keystrokesSpaceY;
        this.keystrokesScale = fresh.keystrokesScale; this.keystrokesColor = fresh.keystrokesColor;
        this.keystrokesChroma = fresh.keystrokesChroma; this.keystrokesBgColor = fresh.keystrokesBgColor;
        this.keystrokesBgOpacity = fresh.keystrokesBgOpacity;

        this.potionHudEnabled = fresh.potionHudEnabled; this.potionHudX = fresh.potionHudX; this.potionHudY = fresh.potionHudY;
        this.potionHudScale = fresh.potionHudScale; this.potionHudColor = fresh.potionHudColor;
        this.potionHudChroma = fresh.potionHudChroma; this.potionHudBgColor = fresh.potionHudBgColor;
        this.potionHudBgOpacity = fresh.potionHudBgOpacity; this.potionHudRightAlign = fresh.potionHudRightAlign;
        this.potionHudLowTimeBlink = fresh.potionHudLowTimeBlink; this.potionHudHideInfinite = fresh.potionHudHideInfinite;

        this.paperDollEnabled = fresh.paperDollEnabled; this.paperDollDynamic = fresh.paperDollDynamic;
        this.paperDollX = fresh.paperDollX; this.paperDollY = fresh.paperDollY; this.paperDollScale = fresh.paperDollScale;

        this.bedwarsTipsEnabled = fresh.bedwarsTipsEnabled; this.bedwarsTipsDemo = fresh.bedwarsTipsDemo;
        this.bedwarsTipsX = fresh.bedwarsTipsX; this.bedwarsTipsY = fresh.bedwarsTipsY;
        this.bedwarsTipsScale = fresh.bedwarsTipsScale; this.bedwarsTipsColor = fresh.bedwarsTipsColor;
        this.bedwarsTipsChroma = fresh.bedwarsTipsChroma; this.bedwarsTipsBgColor = fresh.bedwarsTipsBgColor;
        this.bedwarsTipsBgOpacity = fresh.bedwarsTipsBgOpacity;

        this.coachTimersEnabled = fresh.coachTimersEnabled; this.coachTimersX = fresh.coachTimersX;
        this.coachTimersY = fresh.coachTimersY; this.coachTimersScale = fresh.coachTimersScale;
        this.coachMicroEnabled = fresh.coachMicroEnabled; this.coachMicroX = fresh.coachMicroX;
        this.coachMicroY = fresh.coachMicroY; this.coachMicroScale = fresh.coachMicroScale;
        this.coachMacroEnabled = fresh.coachMacroEnabled; this.coachMacroX = fresh.coachMacroX;
        this.coachMacroY = fresh.coachMacroY; this.coachMacroScale = fresh.coachMacroScale;
        this.coachNeglectEnabled = fresh.coachNeglectEnabled; this.coachNeglectX = fresh.coachNeglectX;
        this.coachNeglectY = fresh.coachNeglectY; this.coachNeglectScale = fresh.coachNeglectScale;
        this.coachExplainEnabled = fresh.coachExplainEnabled; this.coachExplainX = fresh.coachExplainX;
        this.coachExplainY = fresh.coachExplainY; this.coachExplainScale = fresh.coachExplainScale;

        this.coachPlaystyle = fresh.coachPlaystyle; this.coachPersonality = fresh.coachPersonality;
        this.coachCommentaryLevel = fresh.coachCommentaryLevel; this.coachOrLevel = fresh.coachOrLevel;
        this.coachMasteryMode = fresh.coachMasteryMode; this.coachQueueMode = fresh.coachQueueMode;
        this.coachStrictSafeMode = fresh.coachStrictSafeMode; this.coachCombatQuiet = fresh.coachCombatQuiet;
        this.coachCooldownSec = fresh.coachCooldownSec; this.coachExplainKeyCode = fresh.coachExplainKeyCode;
        this.coachAudioCues = fresh.coachAudioCues; this.coachDeathAutopsy = fresh.coachDeathAutopsy;
        this.coachPostReviewMode = fresh.coachPostReviewMode;
        this.coachNeglectHotbarHighlight = fresh.coachNeglectHotbarHighlight;
        this.coachNeglectIntensity = fresh.coachNeglectIntensity;

        this.focusArrowsEnabled = fresh.focusArrowsEnabled;
        applyFocusArrowsPreset(1);
        this.focusArrowsOffsetX = 0; this.focusArrowsOffsetY = 0;
        this.focusArrowsRadius = 22; this.focusArrowsSpacing = 14;
        this.focusArrowsStyle = 0; this.focusArrowsThickness = 18;
        this.focusArrowsColorMode = 1; this.focusArrowsColor = 0x55D4FF;
        this.focusArrowsOutline = true; this.focusArrowsOutlineColor = 0x0A0C12;
        this.focusArrowsSmoothRotate = true; this.focusArrowsUrgencyRing = true;
        this.focusArrowsDemoPreview = false;
        this.focusArrowsNextKey = Keyboard.KEY_RBRACKET;
        this.focusArrowsAckKey = Keyboard.KEY_LBRACKET;
        this.focusArrowsToggleKey = 0;

        this.scoreboardHudEnabled = fresh.scoreboardHudEnabled; this.scoreboardHideNumbers = fresh.scoreboardHideNumbers;
        this.scoreboardX = fresh.scoreboardX; this.scoreboardY = fresh.scoreboardY;
        this.scoreboardScale = fresh.scoreboardScale; this.scoreboardColor = fresh.scoreboardColor;
        this.scoreboardChroma = fresh.scoreboardChroma; this.scoreboardBgColor = fresh.scoreboardBgColor;
        this.scoreboardBgOpacity = fresh.scoreboardBgOpacity;

        this.chatHudEnabled = fresh.chatHudEnabled; this.chatHudMaxLines = fresh.chatHudMaxLines;
        this.chatHudX = fresh.chatHudX; this.chatHudY = fresh.chatHudY; this.chatHudScale = fresh.chatHudScale;
        this.chatHudColor = fresh.chatHudColor; this.chatHudChroma = fresh.chatHudChroma;
        this.chatHudBgColor = fresh.chatHudBgColor; this.chatHudBgOpacity = fresh.chatHudBgOpacity;

        this.tabHudEnabled = fresh.tabHudEnabled; this.tabHudX = fresh.tabHudX; this.tabHudY = fresh.tabHudY;
        this.tabHudScale = fresh.tabHudScale; this.tabHudColor = fresh.tabHudColor; this.tabHudChroma = fresh.tabHudChroma;
        this.tabHudBgColor = fresh.tabHudBgColor; this.tabHudBgOpacity = fresh.tabHudBgOpacity;

        this.soundMixerEnabled = fresh.soundMixerEnabled;
        this.soundHitEnabled = true; this.soundHitMuted = false; this.soundHitVolume = 100; this.soundHitPitch = 100;
        this.soundExplosionEnabled = true; this.soundExplosionMuted = false; this.soundExplosionVolume = 100; this.soundExplosionPitch = 100;
        this.soundLightningEnabled = true; this.soundLightningMuted = false; this.soundLightningVolume = 100; this.soundLightningPitch = 100;
        this.soundRainEnabled = false; this.soundRainMuted = false; this.soundRainVolume = 100; this.soundRainPitch = 100;
        this.soundPortalEnabled = false; this.soundPortalMuted = false; this.soundPortalVolume = 100; this.soundPortalPitch = 100;
        this.soundGhastEnabled = false; this.soundGhastMuted = false; this.soundGhastVolume = 100; this.soundGhastPitch = 100;

        this.nickSpooferEnabled = fresh.nickSpooferEnabled; this.spoofedNick = fresh.spoofedNick;
        this.nickWordBoundaryGuard = fresh.nickWordBoundaryGuard; this.hideOtherPlayers = fresh.hideOtherPlayers;
        this.rememberMenuPosition = fresh.rememberMenuPosition;
        this.menuKeyCode = fresh.menuKeyCode; this.menuTriggerMode = fresh.menuTriggerMode;
        this.menuModifierKey = fresh.menuModifierKey;
    }

    public void clampValues() {
        jumpFrequency = clamp(jumpFrequency, 0, 100);
        latencyTicks = clamp(latencyTicks, 0, 10);
        jumpDelayTicks = clamp(jumpDelayTicks, 0, 10);
        hitDelayTicks = clamp(hitDelayTicks, 0, 10);
        godPlaceMode = clamp(godPlaceMode, 0, 1);
        godPlaceDelayTicks = clamp(godPlaceDelayTicks, 0, 3);

        if (!isValidBind(godPlaceKeyCode)) godPlaceKeyCode = -98;
        if (!isValidBind(toggleSprintKeyCode)) toggleSprintKeyCode = Keyboard.KEY_G;
        if (!isValidBind(coachExplainKeyCode)) coachExplainKeyCode = Keyboard.KEY_V;

        hitboxTargetMode = clamp(hitboxTargetMode, 0, 2);
        hitboxRange = clamp(hitboxRange, 4, 256);

        hitboxAnimStyle = clamp(hitboxAnimStyle, 0, 8);
        hitboxAnimColor &= 0xFFFFFF;
        hitboxAnimOpacity = clamp(hitboxAnimOpacity, 0, 100);
        hitboxAnimSpeed = clamp(hitboxAnimSpeed, 25, 300);
        hitboxAnimRadiusPad = clamp(hitboxAnimRadiusPad, 0, 40);
        hitboxAnimLineWidth = clamp(hitboxAnimLineWidth, 10, 50);
        hitboxAnimEaseInMs = clamp(hitboxAnimEaseInMs, 0, 1500);

        invisHitboxColor &= 0xFFFFFF;
        blockOutlineWidth = clamp(blockOutlineWidth, 5, 80);
        blockOutlineColor &= 0xFFFFFF;
        blockOutlineOpacity = clamp(blockOutlineOpacity, 0, 100);
        blockOverlayBlendMode = clamp(blockOverlayBlendMode, 0, 2);
        blockOverlayColor &= 0xFFFFFF;
        blockOverlayOpacity = clamp(blockOverlayOpacity, 0, 100);

        critParticleAmount = clamp(critParticleAmount, 0, 500);
        critParticleScale = clamp(critParticleScale, 25, 250);
        sharpParticleAmount = clamp(sharpParticleAmount, 0, 500);
        sharpParticleScale = clamp(sharpParticleScale, 25, 250);

        customTimeTicks = clamp(customTimeTicks, 0, 24000);
        weatherMode = clamp(weatherMode, 0, 4);

        petBunnyScale = clamp(petBunnyScale, 50, 200);
        petDragonScale = clamp(petDragonScale, 50, 200);

        bowTrailColor &= 0xFFFFFF;
        bowTrailOpacity = clamp(bowTrailOpacity, 0, 100);
        bowTrailLength = clamp(bowTrailLength, 8, 60);
        teamLocatorSize = clamp(teamLocatorSize, 50, 200);

        nametagTargetMode = clamp(nametagTargetMode, 0, 2);
        nametagRange = clamp(nametagRange, 8, 256);
        nametagBgColor &= 0xFFFFFF;
        nametagBgOpacity = clamp(nametagBgOpacity, 0, 100);

        distanceRange = clamp(distanceRange, 8, 256);
        distanceOffsetY = clamp(distanceOffsetY, -24, 24);
        enchantRange = clamp(enchantRange, 4, 128);
        enchantOffsetY = clamp(enchantOffsetY, -24, 24);

        customHitColor &= 0xFFFFFF;
        customHitOpacity = clamp(customHitOpacity, 0, 100);

        hudGlowStrength = clamp(hudGlowStrength, 1, 5);
        hudGlowOpacity = clamp(hudGlowOpacity, 0, 100);
        worldGlowStrength = clamp(worldGlowStrength, 1, 5);
        worldGlowOpacity = clamp(worldGlowOpacity, 0, 100);

        parodyCorner = clamp(parodyCorner, 0, 3);
        parodyOffsetX = clamp(parodyOffsetX, 0, 300);
        parodyOffsetY = clamp(parodyOffsetY, 0, 300);
        parodyScale = clamp(parodyScale, 50, 200);
        parodyTextColor &= 0xFFFFFF;
        parodyBgOpacity = clamp(parodyBgOpacity, 0, 100);
        if (parodyHeaderText == null) parodyHeaderText = "Skill Issue+";
        if (parodyLines == null) {
            parodyLines = createDefaultParodyLines();
        } else {
            Iterator<ParodyLine> it = parodyLines.iterator();
            while (it.hasNext()) {
                ParodyLine line = it.next();
                if (line == null || line.text == null) it.remove();
            }
        }

        fpsScale = clamp(fpsScale, 50, 200); fpsColor &= 0xFFFFFF; fpsBgColor &= 0xFFFFFF; fpsBgOpacity = clamp(fpsBgOpacity, 0, 100);
        cpsMode = clamp(cpsMode, 0, 2); cpsScale = clamp(cpsScale, 50, 200); cpsColor &= 0xFFFFFF; cpsBgColor &= 0xFFFFFF; cpsBgOpacity = clamp(cpsBgOpacity, 0, 100);
        keystrokesScale = clamp(keystrokesScale, 50, 200); keystrokesColor &= 0xFFFFFF; keystrokesBgColor &= 0xFFFFFF; keystrokesBgOpacity = clamp(keystrokesBgOpacity, 0, 100);
        potionHudScale = clamp(potionHudScale, 50, 200); potionHudColor &= 0xFFFFFF; potionHudBgColor &= 0xFFFFFF; potionHudBgOpacity = clamp(potionHudBgOpacity, 0, 100);
        paperDollScale = clamp(paperDollScale, 50, 200);

        bedwarsTipsScale = clamp(bedwarsTipsScale, 50, 200); bedwarsTipsColor &= 0xFFFFFF; bedwarsTipsBgColor &= 0xFFFFFF; bedwarsTipsBgOpacity = clamp(bedwarsTipsBgOpacity, 0, 100);
        coachTimersScale = clamp(coachTimersScale, 50, 200);
        coachMicroScale = clamp(coachMicroScale, 50, 200);
        coachMacroScale = clamp(coachMacroScale, 50, 200);
        coachNeglectScale = clamp(coachNeglectScale, 50, 200);
        coachExplainScale = clamp(coachExplainScale, 50, 200);

        coachPlaystyle = clamp(coachPlaystyle, 0, 2);
        coachPersonality = clamp(coachPersonality, 0, 2);
        coachCommentaryLevel = clamp(coachCommentaryLevel, 1, 5);
        coachOrLevel = clamp(coachOrLevel, 0, 3);
        coachMasteryMode = clamp(coachMasteryMode, 0, 2);
        coachQueueMode = clamp(coachQueueMode, 0, 3);
        coachCooldownSec = clamp(coachCooldownSec, 1, 15);
        coachPostReviewMode = clamp(coachPostReviewMode, 0, 3);
        coachNeglectIntensity = clamp(coachNeglectIntensity, 1, 5);

        focusArrowsPreset = clamp(focusArrowsPreset, 0, 4);
        focusArrowsMode = clamp(focusArrowsMode, 0, 2);
        focusArrowsMaxCount = clamp(focusArrowsMaxCount, 1, 6);
        focusArrowsOffsetX = clamp(focusArrowsOffsetX, -120, 120);
        focusArrowsOffsetY = clamp(focusArrowsOffsetY, -120, 120);
        focusArrowsRadius = clamp(focusArrowsRadius, 10, 80);
        focusArrowsSpacing = clamp(focusArrowsSpacing, 4, 40);
        focusArrowsStyle = clamp(focusArrowsStyle, 0, 2);
        focusArrowsSize = clamp(focusArrowsSize, 50, 200);
        focusArrowsThickness = clamp(focusArrowsThickness, 10, 40);
        focusArrowsColorMode = clamp(focusArrowsColorMode, 0, 2);
        focusArrowsColor &= 0xFFFFFF;
        focusArrowsOutlineColor &= 0xFFFFFF;
        focusArrowsBaseOpacity = clamp(focusArrowsBaseOpacity, 10, 100);
        focusArrowsCombatOpacity = clamp(focusArrowsCombatOpacity, 0, 100);
        focusArrowsFadeInMs = clamp(focusArrowsFadeInMs, 0, 1000);
        focusArrowsFadeOutMs = clamp(focusArrowsFadeOutMs, 0, 1500);
        focusArrowsPulseMs = clamp(focusArrowsPulseMs, 400, 3000);

        scoreboardScale = clamp(scoreboardScale, 50, 200); scoreboardColor &= 0xFFFFFF; scoreboardBgColor &= 0xFFFFFF; scoreboardBgOpacity = clamp(scoreboardBgOpacity, 0, 100);
        chatHudScale = clamp(chatHudScale, 50, 200); chatHudColor &= 0xFFFFFF; chatHudBgColor &= 0xFFFFFF; chatHudBgOpacity = clamp(chatHudBgOpacity, 0, 100); chatHudMaxLines = clamp(chatHudMaxLines, 3, 16);
        tabHudScale = clamp(tabHudScale, 50, 200); tabHudColor &= 0xFFFFFF; tabHudBgColor &= 0xFFFFFF; tabHudBgOpacity = clamp(tabHudBgOpacity, 0, 100);

        soundHitVolume = clamp(soundHitVolume, 0, 200); soundHitPitch = clamp(soundHitPitch, 50, 200);
        soundExplosionVolume = clamp(soundExplosionVolume, 0, 200); soundExplosionPitch = clamp(soundExplosionPitch, 50, 200);
        soundLightningVolume = clamp(soundLightningVolume, 0, 200); soundLightningPitch = clamp(soundLightningPitch, 50, 200);
        soundRainVolume = clamp(soundRainVolume, 0, 200); soundRainPitch = clamp(soundRainPitch, 50, 200);
        soundPortalVolume = clamp(soundPortalVolume, 0, 200); soundPortalPitch = clamp(soundPortalPitch, 50, 200);
        soundGhastVolume = clamp(soundGhastVolume, 0, 200); soundGhastPitch = clamp(soundGhastPitch, 50, 200);

        if (spoofedNick == null || spoofedNick.trim().isEmpty()) spoofedNick = "WashedPlayer";
        if (menuKeyCode <= 0 || menuKeyCode >= 256) menuKeyCode = Keyboard.KEY_H;
        menuTriggerMode = clamp(menuTriggerMode, 0, 2);
        if (menuModifierKey <= 0 || menuModifierKey >= 256) menuModifierKey = Keyboard.KEY_LCONTROL;
    }

    private static boolean isValidBind(int code) {
        return (code >= -100 && code <= -85) || (code > 0 && code < 256);
    }

    private static int clamp(int val, int min, int max) {
        return val < min ? min : (val > max ? max : val);
    }
}
