package com.github.tartaricacid.touhoulittlemaid.tileentity;

import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

import com.github.tartaricacid.touhoulittlemaid.util.Utf16Text;

/**
 * PORT: upstream {@code TileEntityModelSwitcher.java}. Upstream keeps a list
 * of model/name/facing presets edited through a GUI. The port uses NBT
 * and S35 tile updates for presets, binding and selection.
 */
public class TileEntityModelSwitcher extends TileEntity {

    public static final int MAX_PRESETS = 16;
    public static final String ENTITY_UUID = "entity_uuid";
    public static final String LIST_INDEX = "list_index";
    private static final String POWERED_TAG = "powered";
    private static final String EDIT_SESSION_TAG = "edit_session";
    private static final String EDIT_REVISION_TAG = "edit_revision";

    private final UUID editSessionId = UUID.randomUUID();
    private UUID remoteEditSessionId;
    private long editRevision;
    private String uuid;
    private int index;
    private boolean powered;
    private String owner = "";
    private final java.util.List<Preset> presets = new java.util.ArrayList<>();

    public java.util.List<Preset> getPresets() {
        return java.util.Collections.unmodifiableList(presets);
    }

    /** Identifies this live block entity, never a restored item or a replacement at the same coordinates. */
    public UUID getEditSessionId() {
        return worldObj != null && worldObj.isRemote ? remoteEditSessionId : editSessionId;
    }

    /** Runtime-only optimistic version; block replacement is independently guarded by the session UUID. */
    public long getEditRevision() {
        return editRevision;
    }

    public boolean replacePresets(java.util.List<Preset> replacement, int selectedIndex) {
        if (replacement == null || replacement.size() > MAX_PRESETS
            || selectedIndex < 0
            || (replacement.isEmpty() ? selectedIndex != 0 : selectedIndex >= replacement.size())
            || replacement.stream()
                .anyMatch(preset -> preset == null || !preset.valid())) {
            return false;
        }
        java.util.List<Preset> copy = new java.util.ArrayList<>(replacement);
        presets.clear();
        presets.addAll(copy);
        index = selectedIndex;
        editRevision++;
        refresh();
        return true;
    }

    public void setOwner(String owner) {
        this.owner = owner;
        refresh();
    }

    public boolean canEdit(net.minecraft.entity.player.EntityPlayer player) {
        if (!owner.isEmpty()) {
            return owner.equals(
                player.getUniqueID()
                    .toString());
        }
        var maid = findMaid();
        return maid == null ? getUuid() == null : maid.isOwnedBy(player);
    }

    public com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid findMaid() {
        if (worldObj == null || getUuid() == null) {
            return null;
        }
        for (Object candidate : worldObj.loadedEntityList) {
            if (candidate instanceof com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid maid
                && maid.isEntityAlive()
                && maid.getUniqueID()
                    .equals(getUuid())
                && (owner.isEmpty() || owner.equals(maid.func_152113_b()))) {
                return maid;
            }
        }
        return null;
    }

    public void savePreset(int slot, Preset preset) {
        if (!preset.valid() || slot < 0 || slot > presets.size() || slot >= MAX_PRESETS) {
            return;
        }
        if (slot == presets.size()) {
            presets.add(preset);
        } else {
            presets.set(slot, preset);
        }
        editRevision++;
        setIndex(slot);
    }

    public void capturePreset() {
        var maid = findMaid();
        if (maid != null) {
            savePreset(
                presets.size(),
                new Preset(
                    maid.getSkinId(),
                    maid.hasCustomNameTag() ? maid.getCustomNameTag() : "",
                    net.minecraft.util.MathHelper.floor_double(maid.rotationYaw / 90 + 0.5D) & 3));
        }
    }

    public void removePreset() {
        if (index >= 0 && index < presets.size()) {
            presets.remove(index);
            editRevision++;
            setIndex(Math.max(0, Math.min(index, presets.size() - 1)));
        }
    }

    // PORT: upstream BlockModelSwitcher#neighborChanged advances the index before looking up the bound maid.
    public void cyclePreset(boolean forward) {
        if (getUuid() == null || presets.isEmpty()) {
            return;
        }
        setIndex(Math.floorMod(index + (forward ? 1 : -1), presets.size()));
        applyPreset(false);
    }

    public void applyPreset(boolean next) {
        var maid = findMaid();
        if (maid == null) {
            return;
        }
        if (presets.isEmpty()) {
            return;
        }
        if (next) {
            index = (index + 1) % presets.size();
            editRevision++;
        }
        Preset preset = presets.get(Math.floorMod(index, presets.size()));
        maid.setSkinId(preset.model());
        boolean named = !preset.name()
            .isBlank();
        maid.setCustomNameTag(named ? preset.name() : "");
        maid.setAlwaysRenderNameTag(named);
        maid.rotationYaw = preset.facing() * 90.0F;
        maid.rotationYawHead = maid.rotationYaw;
        maid.renderYawOffset = maid.rotationYaw;
        maid.setPositionAndUpdate(Math.floor(maid.posX) + 0.5D, Math.floor(maid.posY), Math.floor(maid.posZ) + 0.5D);
        refresh();
    }

    public void writeSettings(NBTTagCompound compound) {
        if (uuid != null) {
            compound.setString(ENTITY_UUID, uuid);
        }
        compound.setString("Owner", owner);
        compound.setInteger(LIST_INDEX, index);
        net.minecraft.nbt.NBTTagList list = new net.minecraft.nbt.NBTTagList();
        for (Preset preset : presets) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("Model", preset.model());
            tag.setString("Name", preset.name());
            tag.setInteger("Facing", preset.facing());
            list.appendTag(tag);
        }
        compound.setTag("info_list", list);
    }

    public void readSettings(NBTTagCompound compound) {
        editRevision++;
        uuid = compound.getString(ENTITY_UUID);
        owner = compound.getString("Owner");
        index = compound.getInteger(LIST_INDEX);
        presets.clear();
        net.minecraft.nbt.NBTTagList list = compound.getTagList("info_list", 10);
        for (int i = 0; i < list.tagCount() && i < MAX_PRESETS; i++) {
            NBTTagCompound tag = list.getCompoundTagAt(i);
            Preset preset = new Preset(tag.getString("Model"), tag.getString("Name"), tag.getInteger("Facing"));
            if (preset.valid()) {
                presets.add(preset);
            }
        }
        index = Math.max(0, Math.min(index, Math.max(0, presets.size() - 1)));
    }

    public record Preset(String model, String name, int facing) {

        public boolean valid() {
            return model != null && model.length() <= 128
                && model.matches("[a-z0-9_.-]+(:[a-z0-9_./-]+)?")
                && name != null
                && name.length() <= 64
                && Utf16Text.isWellFormed(name)
                && !name.matches("(?s).*[\\p{Cntrl}\\u00a7].*")
                && facing >= 0
                && facing < 4;
        }
    }

    public UUID getUuid() {
        if (this.uuid == null || this.uuid.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(this.uuid);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public void setUuid(UUID uuid) {
        this.uuid = uuid == null ? null : uuid.toString();
        refresh();
    }

    public int getIndex() {
        return this.index;
    }

    public void setIndex(int index) {
        if (this.index != index) editRevision++;
        this.index = index;
        refresh();
    }

    public boolean isPowered() {
        return this.powered;
    }

    public void setPowered(boolean powered) {
        this.powered = powered;
        markDirty();
    }

    public void refresh() {
        markDirty();
        if (this.worldObj != null && !this.worldObj.isRemote) {
            this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        writeSettings(compound);

    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        readSettings(compound);
        // A chunk load starts a new edge detector. Only live client packets carry power.
        this.powered = false;
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound compound = new NBTTagCompound();
        writeToNBT(compound);
        compound.setBoolean(POWERED_TAG, this.powered);
        compound.setString(EDIT_SESSION_TAG, editSessionId.toString());
        compound.setLong(EDIT_REVISION_TAG, editRevision);
        return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 1, compound);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        NBTTagCompound compound = packet.func_148857_g();
        readFromNBT(compound);
        this.powered = compound.getBoolean(POWERED_TAG);
        editRevision = compound.getLong(EDIT_REVISION_TAG);
        try {
            remoteEditSessionId = UUID.fromString(compound.getString(EDIT_SESSION_TAG));
        } catch (IllegalArgumentException ignored) {
            remoteEditSessionId = null;
        }
    }
}
