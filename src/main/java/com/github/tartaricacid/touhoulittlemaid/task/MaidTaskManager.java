package com.github.tartaricacid.touhoulittlemaid.task;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;

/**
 * 1.7.10 task registry. Upstream uses a Forge registry; a simple ordered map
 * is enough while only built-in tasks exist.
 */
public final class MaidTaskManager {

    private static final Map<String, IMaidTask> TASKS = new LinkedHashMap<>();

    private MaidTaskManager() {}

    public static void register(IMaidTask task) {
        TASKS.put(task.getId(), task);
    }

    public static IMaidTask get(String id) {
        return TASKS.get(id);
    }

    public static Iterable<String> ids() {
        return TASKS.keySet();
    }

    /** Registration-ordered task list, used by the task switcher. */
    public static List<IMaidTask> getTaskList() {
        return new ArrayList<>(TASKS.values());
    }

    /** Next task id in registration order, wrapping around. */
    public static String next(String current) {
        List<String> ids = new ArrayList<>(TASKS.keySet());
        if (ids.isEmpty()) {
            return current;
        }
        int index = ids.indexOf(current);
        return ids.get((index + 1) % ids.size());
    }
}
