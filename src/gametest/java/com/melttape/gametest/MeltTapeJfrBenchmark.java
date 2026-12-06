package com.melttape.gametest;

import com.melttape.MeltTapeClientMod;
import com.melttape.client.capture.ClientCaptureController;
import com.melttape.client.ui.MeltTapeScreen;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import jdk.jfr.Configuration;
import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordedMethod;
import jdk.jfr.consumer.RecordedStackTrace;
import jdk.jfr.consumer.RecordedThread;
import jdk.jfr.consumer.RecordingFile;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Opt-in Java Flight Recorder (JFR) performance benchmark harness executed inside Client GameTest
 * when {@code MELTTAPE_JFR_BENCH=1} or {@code -Dmelttape.jfr.bench=true} is set.
 */
@SuppressWarnings("UnstableApiUsage")
public final class MeltTapeJfrBenchmark {
	private static final Logger LOGGER = LoggerFactory.getLogger("melt_tape_jfr");
	private static final int WARMUP_TICKS = 15;
	private static final int MEASURE_TICKS = 80;
	private static final int SAMPLE_INTERVAL_TICKS = 10;

	private MeltTapeJfrBenchmark() {
	}

	public static boolean isEnabled() {
		return "1".equals(System.getenv("MELTTAPE_JFR_BENCH"))
				|| Boolean.getBoolean("melttape.jfr.bench");
	}

	public static void run(ClientGameTestContext context) throws Exception {
		String outEnv = System.getenv("MELTTAPE_JFR_OUT");
		Path outDir = (outEnv != null && !outEnv.isBlank())
				? Path.of(outEnv.trim()).toAbsolutePath()
				: Path.of("jfr-reports").toAbsolutePath();
		Files.createDirectories(outDir);

		List<ScenarioSummary> summaries = new ArrayList<>();

		// 1. Baseline: in-world idle with continuous pre-roll OFF
		summaries.add(runScenario(context, outDir, "01_idle_preroll_off", false, 0, 1280, 720, 30, false));

		// 2. Weak-PC capture preset: 720p 30fps pre-roll ON
		summaries.add(runScenario(context, outDir, "02_preroll_720p_30fps", true, 15, 1280, 720, 30, false));

		// 3. Heavy capture preset: 1080p 60fps pre-roll ON
		summaries.add(runScenario(context, outDir, "03_preroll_1080p_60fps", true, 15, 1920, 1080, 60, false));

		// 4. Book UI + clip playback with pre-roll OFF
		summaries.add(runScenario(context, outDir, "04_book_ui_playback", false, 0, 1280, 720, 30, true));

		StringBuilder report = new StringBuilder();
		report.append("=== Journal Included JFR Performance Benchmark ===\n");
		report.append("Output Directory: ").append(outDir).append('\n');
		report.append(String.format(Locale.ROOT,
				"%-24s | %6s | %9s | %8s | %8s | %7s | %8s%n",
				"Scenario", "AvgFPS", "AllocMB/s", "TotalMB", "GC(cnt)", "GCmaxMs", "CPU%"));
		report.append("-".repeat(84)).append('\n');
		for (ScenarioSummary s : summaries) {
			report.append(String.format(Locale.ROOT,
					"%-24s | %6.1f | %9.1f | %8.1f | %8d | %7.1f | %7.1f%%%n",
					s.name, s.avgFps, s.allocMbPerSec, s.totalAllocMb, s.gcCount, s.gcMaxMs, s.avgCpuPct));
		}
		report.append('\n');
		for (ScenarioSummary s : summaries) {
			report.append("--- Scenario: ").append(s.name)
					.append(" (wall=").append(s.wallMs).append("ms, bufferedFrames=").append(s.bufferedFrames)
					.append(", samples=").append(s.renderSamples).append(") ---\n");
			report.append("  Top Render Thread Methods:\n");
			for (String line : s.topRenderMethods) {
				report.append("    ").append(line).append('\n');
			}
			report.append("  Top Journal Included (com.melttape.*) Methods:\n");
			if (s.topModMethods.isEmpty()) {
				report.append("    (no samples)\n");
			} else {
				for (String line : s.topModMethods) {
					report.append("    ").append(line).append('\n');
				}
			}
			report.append("  Top Allocating Frames:\n");
			for (String line : s.topAllocFrames) {
				report.append("    ").append(line).append('\n');
			}
			report.append('\n');
		}

		Path reportFile = outDir.resolve("jfr_report.txt");
		Files.writeString(reportFile, report.toString());
		LOGGER.info("\n{}", report);
	}

	private static ScenarioSummary runScenario(
			ClientGameTestContext context,
			Path outDir,
			String name,
			boolean clipBufferEnabled,
			int preSeconds,
			int maxWidth,
			int maxHeight,
			int targetFps,
			boolean openBookScreen) throws Exception {
		context.runOnClient(mc -> {
			var cfg = MeltTapeClientMod.configManager().config();
			cfg.clipBufferEnabled = clipBufferEnabled;
			cfg.preSeconds = preSeconds;
			cfg.maxWidth = maxWidth;
			cfg.maxHeight = maxHeight;
			cfg.targetFps = targetFps;
			MeltTapeClientMod.configManager().save();
			ClientCaptureController.instance().coordinator().clearBuffer();
			ClientCaptureController.instance().reloadFromConfig();
			mc.setScreenAndShow(openBookScreen ? new MeltTapeScreen() : null);
		});

		context.waitTicks(WARMUP_TICKS);

		Path jfrFile = outDir.resolve(name + ".jfr");
		List<Integer> fpsSamples = new ArrayList<>();
		long startMs;
		long endMs;

		Configuration profile = Configuration.getConfiguration("profile");
		try (Recording recording = new Recording(profile)) {
			recording.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(5));
			recording.enable("jdk.ObjectAllocationInNewTLAB");
			recording.enable("jdk.ObjectAllocationOutsideTLAB");
			recording.enable("jdk.GarbageCollection");
			recording.enable("jdk.CPULoad").withPeriod(Duration.ofMillis(250));
			recording.setName(name);

			startMs = System.currentTimeMillis();
			recording.start();

			int remaining = MEASURE_TICKS;
			while (remaining > 0) {
				int step = Math.min(SAMPLE_INTERVAL_TICKS, remaining);
				context.waitTicks(step);
				remaining -= step;
				int fps = context.computeOnClient(mc -> mc.getFps());
				fpsSamples.add(fps);
			}

			recording.stop();
			endMs = System.currentTimeMillis();
			recording.dump(jfrFile);
		}

		int bufferedFrames = context.computeOnClient(
				mc -> ClientCaptureController.instance().coordinator().bufferedFrameCount());
		long wallMs = Math.max(1L, endMs - startMs);
		double avgFps = fpsSamples.stream().mapToInt(Integer::intValue).average().orElse(0.0);

		return parseJfr(name, jfrFile, wallMs, avgFps, bufferedFrames);
	}

	private static ScenarioSummary parseJfr(
			String name,
			Path jfrFile,
			long wallMs,
			double avgFps,
			int bufferedFrames) throws Exception {
		List<RecordedEvent> events = RecordingFile.readAllEvents(jfrFile);

		long totalAllocBytes = 0L;
		int gcCount = 0;
		double gcMaxMs = 0.0;
		double cpuSum = 0.0;
		int cpuCount = 0;
		int renderSamples = 0;

		Map<String, Integer> renderMethodCounts = new HashMap<>();
		Map<String, Integer> modMethodCounts = new HashMap<>();
		Map<String, Long> allocFrameBytes = new HashMap<>();

		for (RecordedEvent ev : events) {
			String typeName = ev.getEventType().getName();
			switch (typeName) {
				case "jdk.ExecutionSample" -> {
					RecordedThread thread = ev.getThread("sampledThread");
					String threadName = thread != null ? thread.getJavaName() : "";
					RecordedStackTrace stack = ev.getStackTrace();
					if (stack == null || stack.getFrames().isEmpty()) {
						continue;
					}
					List<RecordedFrame> frames = stack.getFrames();
					if ("Render thread".equals(threadName)) {
						renderSamples++;
						String top = formatFrame(frames.get(0));
						renderMethodCounts.merge(top, 1, Integer::sum);
					}
					// Find deepest/first com.melttape.* frame in the stack
					for (RecordedFrame f : frames) {
						String formatted = formatFrame(f);
						if (formatted.startsWith("com.melttape.")) {
							modMethodCounts.merge(formatted + " [" + threadName + "]", 1, Integer::sum);
							break;
						}
					}
				}
				case "jdk.ObjectAllocationInNewTLAB" -> {
					long bytes = ev.hasField("tlabSize") ? ev.getLong("tlabSize") : 0L;
					totalAllocBytes += bytes;
					recordAllocFrame(ev.getStackTrace(), bytes, allocFrameBytes);
				}
				case "jdk.ObjectAllocationOutsideTLAB" -> {
					long bytes = ev.hasField("allocationSize") ? ev.getLong("allocationSize") : 0L;
					totalAllocBytes += bytes;
					recordAllocFrame(ev.getStackTrace(), bytes, allocFrameBytes);
				}
				case "jdk.GarbageCollection" -> {
					gcCount++;
					double durMs = ev.getDuration().toNanos() / 1_000_000.0;
					if (durMs > gcMaxMs) {
						gcMaxMs = durMs;
					}
				}
				case "jdk.CPULoad" -> {
					float user = ev.hasField("jvmUser") ? ev.getFloat("jvmUser") : 0f;
					float sys = ev.hasField("jvmSystem") ? ev.getFloat("jvmSystem") : 0f;
					cpuSum += (user + sys) * 100.0;
					cpuCount++;
				}
				default -> {
				}
			}
		}

		double totalAllocMb = totalAllocBytes / (1024.0 * 1024.0);
		double allocMbPerSec = totalAllocMb / (wallMs / 1000.0);
		double avgCpuPct = cpuCount > 0 ? cpuSum / cpuCount : 0.0;

		List<String> topRender = renderMethodCounts.entrySet().stream()
				.sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
				.limit(10)
				.map(e -> String.format(Locale.ROOT, "%4d  %s", e.getValue(), e.getKey()))
				.toList();

		List<String> topMod = modMethodCounts.entrySet().stream()
				.sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
				.limit(10)
				.map(e -> String.format(Locale.ROOT, "%4d  %s", e.getValue(), e.getKey()))
				.toList();

		List<String> topAlloc = allocFrameBytes.entrySet().stream()
				.sorted(Map.Entry.<String, Long>comparingByValue(Comparator.naturalOrder()).reversed())
				.limit(5)
				.map(e -> String.format(Locale.ROOT, "%6.1f MB  %s", e.getValue() / (1024.0 * 1024.0), e.getKey()))
				.toList();

		return new ScenarioSummary(
				name, wallMs, avgFps, allocMbPerSec, totalAllocMb,
				gcCount, gcMaxMs, avgCpuPct, bufferedFrames, renderSamples,
				topRender, topMod, topAlloc);
	}

	private static void recordAllocFrame(
			RecordedStackTrace stack,
			long bytes,
			Map<String, Long> allocFrameBytes) {
		if (stack == null || stack.getFrames().isEmpty() || bytes <= 0L) {
			return;
		}
		List<RecordedFrame> frames = stack.getFrames();
		String chosen = formatFrame(frames.get(0));
		for (RecordedFrame f : frames) {
			String s = formatFrame(f);
			if (s.startsWith("com.melttape.")) {
				chosen = s;
				break;
			}
		}
		allocFrameBytes.merge(chosen, bytes, Long::sum);
	}

	private static String formatFrame(RecordedFrame frame) {
		if (frame == null) {
			return "<unknown>";
		}
		RecordedMethod m = frame.getMethod();
		if (m == null) {
			return "<native>";
		}
		String cls = m.getType() != null ? m.getType().getName() : "";
		return cls + "#" + m.getName();
	}

	private record ScenarioSummary(
			String name,
			long wallMs,
			double avgFps,
			double allocMbPerSec,
			double totalAllocMb,
			int gcCount,
			double gcMaxMs,
			double avgCpuPct,
			int bufferedFrames,
			int renderSamples,
			List<String> topRenderMethods,
			List<String> topModMethods,
			List<String> topAllocFrames) {
	}
}
