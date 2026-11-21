package com.eliotlash.mclib.events;

import java.awt.image.BufferedImage;

import com.eliotlash.mclib.utils.resources.MultiResourceLocation;

import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class MultiskinProcessedEvent extends Event {

    public MultiResourceLocation location;
    public BufferedImage image;

    public MultiskinProcessedEvent(MultiResourceLocation location, BufferedImage image) {
        this.location = location;
        this.image = image;
    }
}
