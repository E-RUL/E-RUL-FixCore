package com.erul.fixcore.editor;

import codechicken.nei.drawable.DrawableBuilder;
import codechicken.nei.drawable.DrawableResource;

/** NEI 2.8.178 removed the standalone slot. Use the first cell of its backpack panel. */
final class WorkbenchTextures {
    static final DrawableResource SLOT = new DrawableBuilder("nei:textures/gui/inv.png", 30, 121, 18, 18).build();

    private WorkbenchTextures() {}
}
