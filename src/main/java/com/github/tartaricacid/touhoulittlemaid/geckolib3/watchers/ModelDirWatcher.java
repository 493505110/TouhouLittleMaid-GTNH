package com.github.tartaricacid.touhoulittlemaid.geckolib3.watchers;

import java.io.File;

import com.github.tartaricacid.touhoulittlemaid.geckolib3.resource.ModelLibrary;

public class ModelDirWatcher extends AbstractDirWatcher {

    public ModelDirWatcher(File file) {
        super(file.toPath(), true);
    }

    @Override
    public void processCreate(File path) {
        String name = path.getName();
        if (!name.endsWith(".json")) return;
        ModelLibrary.instance.storeModel(path);
    }

    @Override
    public void processDelete(File path) {
        String name = path.getName();
        if (!name.endsWith(".json")) return;
        ModelLibrary.instance.remove(path);
    }

    @Override
    public void processModify(File path) {
        String name = path.getName();
        if (!name.endsWith(".json")) return;
        ModelLibrary.instance.storeModel(path);
    }
}
