package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.net.JarURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.CodeSource;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.ILittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.backpack.IBackpackData;
import com.github.tartaricacid.touhoulittlemaid.api.backpack.IMaidBackpack;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidBackpackContainer;
import com.github.tartaricacid.touhoulittlemaid.item.BackpackLevel;

import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** MIT. Unrelated namespace exercises only the public extension contract, never the built-in ID branches. */
final class BackpackExtensionFixture implements IMaidBackpack {

    static final String ID = "backpack_extension_smoke:probe";
    static final Item ITEM = new Item().setUnlocalizedName("backpack_extension_smoke.probe");
    static final Item DISPLAY = new Item().setMaxDamage(100);
    static final BackpackExtensionFixture BACKPACK = new BackpackExtensionFixture();
    static volatile int puts;
    static volatile int takes;
    static volatile int tombstones;
    static volatile int models;
    static volatile int textures;
    static volatile int offsets;
    private static int directRegistrations;
    static int returnCount = 1;
    static boolean translateDisplay = true;

    static void registerItems() {
        GameRegistry.registerItem(ITEM, "probe_backpack");
        GameRegistry.registerItem(DISPLAY, "probe_display");
    }

    static void registerBackpack() {
        require(!isAddonJar(), "independent addon uses the discovered provider instead of direct test registration");
        ++directRegistrations;
        BackpackManager.add(BACKPACK);
    }

    static boolean isAddonJar() {
        return Boolean.getBoolean("tlm.backpack.addonJar");
    }

    static void verifyAddonJar(String side, Class<?>... entryPoints) {
        if (!isAddonJar()) return;
        require(BackpackExtensionProvider.instances == 1, "ASM discovery constructs exactly one backpack provider");
        require(BackpackExtensionProvider.registrations == 1, "postInit invokes exactly one backpack registration");
        require(directRegistrations == 0, "addon contract never uses direct test registration");
        int discovered = 0;
        for (ILittleMaid extension : TouhouLittleMaid.EXTENSIONS) {
            if (extension.getClass() == BackpackExtensionProvider.class) ++discovered;
        }
        require(discovered == 1, "production extension list contains the discovered backpack provider exactly once");
        require(
            BackpackManager.find(ID) == BACKPACK && BackpackManager.find(ITEM) == BACKPACK,
            "provider registers both backpack lookups");
        try {
            Path mods = Paths.get("mods")
                .toRealPath();
            Path jar = addonSource(BackpackExtensionProvider.class, mods);
            for (Class<?> type : new Class<?>[] { BackpackExtensionFixture.class, Data.class, ProbeContainer.class,
                BackpackExtensionSmoke.class }) {
                require(
                    jar.equals(addonSource(type, mods)),
                    "common addon class shares the independent jar: " + type.getName());
            }
            for (Class<?> type : entryPoints) {
                require(
                    jar.equals(addonSource(type, mods)),
                    "runtime addon class shares the independent jar: " + type.getName());
            }
            System.out.println(
                "MAID_BACKPACK_EXTENSION_ADDON_DISCOVERY_PASS side=" + side
                    + " instances="
                    + BackpackExtensionProvider.instances
                    + " registrations="
                    + BackpackExtensionProvider.registrations
                    + " directRegistrations="
                    + directRegistrations
                    + " jar="
                    + jar);
        } catch (Exception failure) {
            throw new AssertionError("verify independent addon class sources on " + side, failure);
        }
    }

    private static Path addonSource(Class<?> type, Path mods) throws Exception {
        CodeSource source = type.getProtectionDomain()
            .getCodeSource();
        require(source != null, "addon class has an inspectable CodeSource: " + type.getName());
        URL location = source.getLocation();
        if ("jar".equals(location.getProtocol())) {
            // RFB/LaunchWrapper can expose a jar-entry URL as CodeSource instead of its outer file URL.
            JarURLConnection connection = (JarURLConnection) location.openConnection();
            connection.setUseCaches(false);
            location = connection.getJarFileURL();
        }
        require("file".equals(location.getProtocol()), "addon source resolves to a local jar: " + location);
        Path jar = Paths.get(location.toURI())
            .toRealPath();
        require(
            Files.isRegularFile(jar) && jar.getFileName()
                .toString()
                .endsWith(".jar") && mods.equals(jar.getParent()),
            "addon class loads from an independent jar directly inside the isolated mods directory: " + type.getName()
                + " source="
                + jar);
        return jar;
    }

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public Item getItem() {
        return ITEM;
    }

    @Override
    public int getAvailableMaxContainerIndex() {
        return BackpackLevel.SMALL_CAPACITY;
    }

    @Override
    public boolean hasBackpackData() {
        return true;
    }

    @Override
    public IBackpackData getBackpackData(EntityMaid maid) {
        return new Data();
    }

    @Override
    public void onPutOn(ItemStack stack, EntityPlayer player, EntityMaid maid) {
        require(stack != null && stack == player.getHeldItem(), "equip hook receives the actual held remainder");
        Data data = (Data) maid.getBackpackData();
        data.value = stack.hasTagCompound() ? stack.getTagCompound()
            .getInteger("Value") : 0;
        ++puts;
    }

    @Override
    public ItemStack getTakeOffItemStack(ItemStack replacement, EntityPlayer player, EntityMaid maid) {
        ItemStack result = new ItemStack(ITEM, returnCount);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("Value", ((Data) maid.getBackpackData()).value);
        result.setTagCompound(tag);
        return result;
    }

    @Override
    public void onTakeOff(ItemStack stack, EntityPlayer player, EntityMaid maid) {
        Data data = (Data) maid.getBackpackData();
        if (data.cargo != null) {
            maid.entityDropItem(data.cargo, 0);
            data.cargo = null;
        }
        ++takes;
    }

    @Override
    public void onSpawnTombstone(EntityMaid maid, EntityTombstone tombstone) {
        require(ID.equals(maid.getMaidBackpackId()), "grave hook sees attached backpack");
        Data data = (Data) maid.getBackpackData();
        if (data.cargo != null) {
            tombstone.insertItem(data.cargo);
            data.cargo = null;
        }
        ++tombstones;
    }

    @Override
    public Container createContainer(EntityPlayer player, EntityMaid maid) {
        return new ProbeContainer(player, maid);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Object createClientGui(EntityPlayer player, EntityMaid maid) {
        return new BackpackExtensionClientSmoke.ProbeGui(player, maid);
    }

    @Override
    public ResourceLocation getBackpackModel() {
        ++models;
        return new ResourceLocation("touhou_little_maid", "models/bedrock/entity/backpack/small_backpack.json");
    }

    @Override
    public ResourceLocation getBackpackTexture() {
        ++textures;
        return new ResourceLocation("touhou_little_maid", "textures/bedrock/entity/backpack/small_backpack.png");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void offsetBackpackItem(EntityMaid maid) {
        ++offsets;
        if (translateDisplay) GL11.glTranslatef(0.5F, 0.25F, -0.125F);
    }

    static final class ProbeContainer extends MaidBackpackContainer {

        ProbeContainer(EntityPlayer player, EntityMaid maid) {
            super(player.inventory, maid, BACKPACK);
        }
    }

    static final class Data implements IBackpackData {

        int value = 17;
        int ticks;
        ItemStack cargo;

        @Override
        public void load(NBTTagCompound tag, EntityMaid maid) {
            value = tag.getInteger("Value");
            ticks = tag.getInteger("Ticks");
            cargo = tag.hasKey("Cargo", 10) ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Cargo")) : null;
        }

        @Override
        public void save(NBTTagCompound tag, EntityMaid maid) {
            tag.setInteger("Value", value);
            tag.setInteger("Ticks", ticks);
            if (cargo != null) tag.setTag("Cargo", cargo.writeToNBT(new NBTTagCompound()));
        }

        @Override
        public void serverTick(EntityMaid maid) {
            ++ticks;
        }

        @Override
        public int getFieldCount() {
            return 1;
        }

        @Override
        public int getField(int index) {
            return value;
        }

        @Override
        public void setField(int index, int updated) {
            value = updated;
        }
    }

    static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
