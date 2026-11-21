package com.github.tartaricacid.touhoulittlemaid.gui.widget;

import java.util.List;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** PORT: upstream {@code api/client/gui/ITooltipButton}. */
@SideOnly(Side.CLIENT)
public interface ITooltipButton {

    /** Lines rendered by the parent screen while the mouse is over the button. */
    List<String> getTooltip();
}
