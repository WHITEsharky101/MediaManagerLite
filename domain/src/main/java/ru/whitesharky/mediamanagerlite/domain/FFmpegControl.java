package ru.whitesharky.mediamanagerlite.domain;

import lombok.extern.slf4j.Slf4j;
import net.bramp.ffmpeg.FFmpeg;
import net.bramp.ffmpeg.FFprobe;
import net.bramp.ffmpeg.builder.FFprobeBuilder;
import net.bramp.ffmpeg.probe.FFmpegProbeResult;


import java.io.*;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;

@Slf4j
public class FFmpegControl {
    private static final String FFPROBE = "ffprobe";
    private static final String FFMPEG = "ffmpeg";
    private final String path;
    private final ThreadLocal<FFprobe> ffprobeThreadLocal = new ThreadLocal<>();
    private boolean busy;
    private FFmpeg ffmpeg;
    private FFprobe ffprobe;

    public FFmpegControl(String path) {
        this.path = path;
        this.busy = false;
    }

    public synchronized boolean isBusy() {
        return busy;
    }

    public synchronized void setBusy(boolean busy) {
        this.busy = busy;
    }

    public synchronized void release() {
        this.busy = false;
    }

    private FFprobe getFFprobe() throws IOException, InvalidPathException {
        FFprobe ffprobe = ffprobeThreadLocal.get();
        if (ffprobe == null) {
            ffprobe = new FFprobe(Path.of(path, FFPROBE).toString());
            ffprobe.setProcessOutputStream(SILENT_OUTPUT);
            ffprobeThreadLocal.set(ffprobe);
        }
        return ffprobe;
    }

    public void cleanThreadResources() {
        try {
            if (ffprobeThreadLocal.get() != null) {
                ffprobeThreadLocal.remove();
            }
        } catch (Exception e) {
            log.warn("Error cleaning FFmpeg resources", e);
        }
    }

    public FFmpeg getFFmpeg() throws IOException {
        if (this.ffmpeg == null) {
            this.ffmpeg = new FFmpeg(Path.of(path, FFMPEG).toString());
            return this.ffmpeg;
        }
        return ffmpeg;
    }

    private static final Appendable SILENT_OUTPUT = new Appendable() {
        @Override
        public Appendable append(CharSequence csq) {
            return this;
        }

        @Override
        public Appendable append(CharSequence csq, int start, int end) {
            return this;
        }

        @Override
        public Appendable append(char c) {
            return this;
        }
    };

    public FFmpegProbeResult getProbeResult(String filePath) {
        try {
            return getFFprobe().probe(new FFprobeBuilder()
                    .setInput(filePath)
                    .setShowChapters(false)
                    .setShowFormat(false)
                    .addExtraArgs("-threads", "0")
                    .build());
        } catch (IOException ex) {
            log.error("Probe error in file {}", filePath, ex);
            return null;
        } catch (InvalidPathException ex) {
            log.error("Wrong ffmpeg path {}", filePath, ex);
            return null;
        }
    }
}
