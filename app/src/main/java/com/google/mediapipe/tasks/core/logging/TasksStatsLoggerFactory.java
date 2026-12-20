package com.google.mediapipe.tasks.core.logging;

import android.content.Context;

/** Offline variant of the MediaPipe factory. No event transport is packaged. */
public final class TasksStatsLoggerFactory {
    public static TasksStatsLogger create(Context context, String task, String mode) {
        return TasksStatsDummyLogger.create(context, task, mode);
    }
}
