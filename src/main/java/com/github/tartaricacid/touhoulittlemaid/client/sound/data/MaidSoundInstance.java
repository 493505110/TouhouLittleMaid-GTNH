package com.github.tartaricacid.touhoulittlemaid.client.sound.data;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

// MIT. PORT: upstream client/sound/data/MaidSoundInstance — 1.7.10 tickable sound with native voice pools.
@SideOnly(Side.CLIENT)
public final class MaidSoundInstance extends MovingSound {

    private final EntityMaid maid;
    private final boolean testSound;

    public MaidSoundInstance(String soundName, EntityMaid maid, boolean testSound) {
        super(new ResourceLocation(soundName));
        this.maid = maid;
        this.testSound = testSound;
        updatePosition();
    }

    public static void play(String soundName, EntityMaid maid, boolean testSound) {
        MaidSoundInstance sound = new MaidSoundInstance(soundName, maid, testSound);
        if (sound.canPlaySound()) {
            Minecraft.getMinecraft()
                .getSoundHandler()
                .playSound(sound);
        }
    }

    public boolean canPlaySound() {
        // PORT: Entity has no silent flag in 1.7.10; upstream sets it while the maid sleeps.
        return !maid.isSleeping();
    }

    @Override
    public void update() {
        if (maid.isDead) {
            donePlaying = true;
        } else {
            updatePosition();
        }
    }

    private void updatePosition() {
        xPosF = (float) maid.posX;
        yPosF = (float) maid.posY;
        zPosF = (float) maid.posZ;
    }

    public EntityMaid getMaid() {
        return maid;
    }

    public boolean isTestSound() {
        return testSound;
    }
}
