package com.github.tartaricacid.touhoulittlemaid.task;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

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

    /** PORT: upstream TaskManager#getIdleTask. */
    public static IMaidTask getIdleTask() {
        return TASKS.get(TaskIdle.ID);
    }

    /** PORT: upstream TaskManager#findTask, with string IDs in the 1.7.10 port. */
    public static Optional<IMaidTask> findTask(String id) {
        return Optional.ofNullable(get(id));
    }

    /** Returns a stable registry snapshot for integrations and diagnostics. */
    public static Map<String, IMaidTask> getTaskMap() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(TASKS));
    }

    /** Returns the registration order, including unavailable compatibility IDs. */
    public static List<IMaidTask> getTaskIndex() {
        return Collections.unmodifiableList(new ArrayList<>(TASKS.values()));
    }

    public static Iterable<String> ids() {
        List<String> ids = new ArrayList<>();
        for (IMaidTask task : TASKS.values()) {
            if (task.isAvailable()) {
                ids.add(task.getId());
            }
        }
        return ids;
    }

    /** Registration-ordered task list, used by the task switcher. */
    public static List<IMaidTask> getTaskList() {
        return new ArrayList<>(TASKS.values());
    }

    /** PORT: upstream TaskManager#getNotHiddenTaskList. */
    public static List<IMaidTask> getNotHiddenTaskList(EntityMaid maid) {
        List<IMaidTask> tasks = new ArrayList<>();
        for (IMaidTask task : TASKS.values()) {
            if (task.isAvailable() && !task.isHidden(maid)) {
                tasks.add(task);
            }
        }
        return tasks;
    }

    /** Next task id in registration order, wrapping around. */
    public static String next(String current) {
        List<String> ids = new ArrayList<>();
        for (String id : ids()) {
            ids.add(id);
        }
        if (ids.isEmpty()) {
            return current;
        }
        int index = ids.indexOf(current);
        return ids.get((index + 1) % ids.size());
    }
}
