package alexiil.mc.mod.load.progress;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

import net.minecraftforge.fml.common.ProgressManager;
import net.minecraftforge.fml.common.ProgressManager.ProgressBar;

import alexiil.mc.mod.load.CustomLoadingScreen;
import alexiil.mc.mod.load.ModLoadingListener;
import alexiil.mc.mod.load.ModLoadingListener.LoaderStage;
import alexiil.mc.mod.load.ModLoadingListener.ModStage;
import alexiil.mc.mod.load.Translation;
import alexiil.mc.mod.load.render.MainSplashRenderer;

public class SingleProgressBarTracker {
    public static final int MAX_PROGRESS = 1 << 20; // about 1,000,000
    public static final double MAX_PROGRESS_D = MAX_PROGRESS;

    private static final int MOD_STAGE_RELOAD = MAX_PROGRESS / 2;
    private static final int MOD_STAGE_POST = MAX_PROGRESS * 9 / 10;
    private static final int MOD_STAGE_COMPLETE = MAX_PROGRESS;

    private static final int RELOAD_COUNT = ReloadPart.values().length;
    private static int reloadIndex = -1;
    private static ReloadPart reloadPart = null;
    private static boolean isInReload = false;
    private static boolean reachedPost = false;
    private static ProgressBar lastReloadBar = null;

    private static String status, subStatus;
    private static int progress;

    /** How long a section is expected to take if there is no timing data from an earlier start. */
    private static final long DEFAULT_SECTION_MILLIS = 3_000L;
    /** The share of the current section that time alone may fill, so the progress never reaches the next section. */
    private static final double MAX_TIMED_SHARE = 0.95;
    /** Extra slow progress when a section takes far longer than expected, so the bar never freezes. */
    private static final long STALL_CREEP_TAU_MILLIS = 60_000L;
    /** How long the bar takes to fill up after the game finished loading, before the game window opens. */
    private static final long COMPLETION_ANIM_MILLIS = 600L;

    /** Smooths the (coarse) raw progress by moving forward within the current section while the game loads. */
    private static volatile double estimatedProgress;
    private static int lastRawProgress;
    private static long lastChangeMillis;
    private static Map<String, Long> expectedSectionMillis = new HashMap<>();
    private static volatile long completeStartMillis = -1L;
    private static double progressAtComplete;

    private static final boolean needsLock = CustomLoadingScreen.useFrame && true;

    public static final Lock updateLock = new ReentrantLock(true);
    private static final LockUnlocker lockUnlocker = () -> updateLock.unlock();
    private static final LockUnlocker no_opUnlocker = () -> {};

    private static boolean hasExpected;
    private static ProgressSectionInfo[] expected;

    private static final List<ProgressSectionInfo> progressSections = new ArrayList<>();
    private static ProgressSectionInfo currentInfo;

    public static LockUnlocker lockUpdate() {
        if (needsLock) {
            updateLock.lock();
            update();
            return lockUnlocker;
        }
        update();
        return no_opUnlocker;
    }

    @FunctionalInterface
    public interface LockUnlocker extends AutoCloseable {
        @Override
        void close();
    }

    private static void update() {
        if (!hasExpected) {
            hasExpected = true;
            LongTermProgressTracker tracker = LongTermProgressTracker.load();
            if (tracker != null) {
                if (Arrays.equals(tracker.modIds, ModLoadingListener.modIds.toArray(new String[0]))) {
                    expected = tracker.infos;
                    Map<String, Long> timings = new HashMap<>();
                    for (ProgressSectionInfo info : expected) {
                        if (info.reloadPart != null) {
                            timings.put("reload:" + info.reloadPart.name(), info.time);
                        } else if (info.modState != null && info.modId != null) {
                            timings.put(info.modState.name() + ":" + info.modId, info.time);
                        }
                    }
                    expectedSectionMillis = timings;
                }
            }
        }

        status = LoaderStage.CONSTRUCT.translate();
        subStatus = "Custom Loading Screen";
        progress = 0;

        ModStage stage = ModLoadingListener.stage;
        boolean hasFinishedModLoad = false;
        int sectionEnd = 0;
        if (stage != null) {
            status = stage.getDisplayText();
            subStatus = stage.getSubDisplayText();
            if (stage.state == LoaderStage.POST_INIT && stage.index == 0) {
                isInReload = false;
                reloadIndex = -1;
                reloadPart = null;
            }
            int from, to, parts = 1, part = 0;
            if (!stage.state.isAfterReload1) {
                from = 0;
                to = MOD_STAGE_RELOAD;
                parts = 4;
                part = stage.state.ordinal();
            } else {
                from = MOD_STAGE_POST;
                to = MOD_STAGE_COMPLETE;
                parts = 2;
                part = stage.state == LoaderStage.LOAD_COMPLETE ? 1 : 0;
                reachedPost = true;
            }
            int diff = to - from;
            int subDiff = diff / parts;

            if (diff < 0) {
                diff = 0;
            }
            progress = from + subDiff * part + stage.getSubProgress(subDiff);
            sectionEnd = from + subDiff * (part + 1);
            hasFinishedModLoad = stage.getNext() == stage;
        }

        Iterator<ProgressBar> i = ProgressManager.barIterator();
        List<String> titles = new ArrayList<>();
        while (i.hasNext()) {
            ProgressBar b = i.next();
            String title = b.getTitle();
            titles.add(title);
            ReloadPart part = getReloadPart(titles);
            if (part != null) {
                isInReload = true;
                lastReloadBar = b;
                if (reloadPart != part) {
                    reloadPart = part;
                    reloadIndex++;
                }
            }
        }
        if (isInReload) {
            int from, to;
            from = MOD_STAGE_RELOAD;
            to = MOD_STAGE_POST;
            int diff = (to - from) / RELOAD_COUNT;
            progress = from + (diff * reloadIndex);
            progress += ((lastReloadBar.getStep() + 1) * diff) / (lastReloadBar.getSteps() + 1);
            sectionEnd = from + diff * (reloadIndex + 1);
            subStatus = lastReloadBar.getMessage();
            if (subStatus.length() > 30) {
                subStatus = subStatus.substring(0, 27) + "...";
            }
            status = reloadPart.translatedTitle;
        } else if (hasFinishedModLoad) {
            progress = MAX_PROGRESS;
            sectionEnd = MAX_PROGRESS;
            status = Translation.translate("customloadingscreen.finishing");
        }

        long now = MainSplashRenderer.getTotalTime();
        String sectionKey = null;
        if (isInReload && reloadPart != null) {
            sectionKey = "reload:" + reloadPart.name();
        } else if (stage != null && stage.index >= 0 && stage.index < ModLoadingListener.modIds.size()) {
            sectionKey = stage.state.name() + ":" + ModLoadingListener.modIds.get(stage.index);
        }
        updateEstimate(now, sectionKey, sectionEnd);
        if (currentInfo != null) {
            if (reloadPart != currentInfo.reloadPart) {
                currentInfo.time = now - currentInfo.time;
                progressSections.add(currentInfo);
                currentInfo = null;
            } else if (!isInReload && stage != null && (stage.state != currentInfo.modState
                || ModLoadingListener.modIds.get(stage.index) != currentInfo.modId)) {
                currentInfo.time = now - currentInfo.time;
                progressSections.add(currentInfo);
                currentInfo = null;
            }
        }
        if (currentInfo == null) {
            if (reloadPart != null) {
                currentInfo = new ProgressSectionInfo(reloadPart, now);
            } else if (stage != null) {
                String modId = ModLoadingListener.modIds.get(stage.index);
                currentInfo = new ProgressSectionInfo(stage.state, modId, now);
            }
        }
    }

    public static List<ProgressSectionInfo> getProgressSections() {
        if (currentInfo != null) {
            currentInfo.time = MainSplashRenderer.getTotalTime() - currentInfo.time;
            progressSections.add(currentInfo);
            currentInfo = null;
        }
        return progressSections;
    }

    private static ReloadPart getReloadPart(List<String> titles) {
        for (ReloadPart part : ReloadPart.values()) {
            if (part.matches(titles)) {
                return part;
            }
        }
        return null;
    }

    public static String getStatusText() {
        return status;
    }

    public static String getSubStatus() {
        return subStatus;
    }

    public static int getProgress() {
        return progress;
    }

    /** @return The smoothed progress, which keeps moving while the game is stuck in a long loading section. */
    public static int getEstimatedProgress() {
        return (int) Math.round(estimatedProgress);
    }

    /** Marks the game as loaded, so the bar fills up completely before the game window opens. */
    public static void markLoadingComplete() {
        if (completeStartMillis < 0L) {
            progressAtComplete = Math.max(estimatedProgress, progress);
            completeStartMillis = System.currentTimeMillis();
        }
    }

    /** @return Whether the bar finished filling up after {@link #markLoadingComplete()}. */
    public static boolean isCompletionAnimationDone() {
        return completeStartMillis >= 0L
            && System.currentTimeMillis() - completeStartMillis >= COMPLETION_ANIM_MILLIS;
    }

    private static void updateEstimate(long now, String sectionKey, int sectionEnd) {
        if (lastChangeMillis == 0L) {
            lastChangeMillis = now;
        }
        if (progress > lastRawProgress) {
            lastRawProgress = progress;
            lastChangeMillis = now;
        }
        estimatedProgress = Math.max(estimatedProgress, progress);
        if (sectionEnd > progress) {
            long expected = sectionKey == null ? DEFAULT_SECTION_MILLIS
                : expectedSectionMillis.getOrDefault(sectionKey, DEFAULT_SECTION_MILLIS);
            long elapsed = now - lastChangeMillis;
            double share = Math.min(MAX_TIMED_SHARE, elapsed / (double) Math.max(1L, expected));
            double creep = progress + (sectionEnd - progress) * share;
            if (creep > estimatedProgress) {
                estimatedProgress = creep;
            }
            long overshoot = elapsed - (long) (expected * MAX_TIMED_SHARE);
            if (overshoot > 0L) {
                double stalled = sectionEnd + (MAX_PROGRESS_D * 0.99 - sectionEnd)
                    * (1.0 - Math.exp(-overshoot / (double) STALL_CREEP_TAU_MILLIS));
                if (stalled > estimatedProgress) {
                    estimatedProgress = stalled;
                }
            }
        }
        if (completeStartMillis >= 0L) {
            double done = Math.min(1.0, (System.currentTimeMillis() - completeStartMillis) / (double) COMPLETION_ANIM_MILLIS);
            double filled = progressAtComplete + (MAX_PROGRESS_D - progressAtComplete) * done;
            if (filled > estimatedProgress) {
                estimatedProgress = filled;
            }
        }
        if (estimatedProgress > MAX_PROGRESS_D) {
            estimatedProgress = MAX_PROGRESS_D;
        }
    }

    public static boolean isInReload() {
        return isInReload;
    }

    public enum ReloadPart {
        MODEL_LOADER_BAKE("ModelLoader: baking", "modelloader.bake"),
        MODEL_LOADER_BLOCKS("ModelLoader: blocks", "modelloader.blocks"),
        MODEL_LOADER_ITEMS("ModelLoader: items", "modelloader.items"),
        // Bit odd, but the first stitch is for allocation (In TextureMap)
        // and the second one is in Stitcher itself
        TEXTURE_LOADING("Texture stitching", "texture.load") {
            @Override
            public boolean matches(List<String> titles) {
                for (String s : titles) {
                    if ("Texture creation".equals(s)) {
                        return false;
                    }
                }
                return super.matches(titles);
            }
        },
        TEXTURE_STITCHING("Texture stitching", "texture.stitch") {
            @Override
            public boolean matches(List<String> titles) {
                boolean foundCreation = false;
                for (String s : titles) {
                    if ("Texture creation".equals(s)) {
                        foundCreation = true;
                        break;
                    }
                }
                if (!foundCreation) return false;
                return super.matches(titles);
            }
        };

        public final String barTitle;
        public final String translatedTitle;

        private ReloadPart(String barTitle, String translateKey) {
            this.barTitle = barTitle;
            this.translatedTitle = Translation.translate("customloadingscreen.mcstate." + translateKey);
        }

        public boolean matches(List<String> titles) {
            return titles.get(titles.size() - 1).equals(barTitle);
        }
    }
}
