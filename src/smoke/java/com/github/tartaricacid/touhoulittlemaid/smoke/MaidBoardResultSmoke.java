// MIT. Real S35 transport and production TESR pixels; the state fixtures do not implement chess rules.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import javax.imageio.ImageIO;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.resources.Language;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.StringUtils;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.IItemRenderer.ItemRenderType;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.common.util.FakePlayer;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.api.game.chess.Position;
import com.github.tartaricacid.touhoulittlemaid.api.game.gomoku.Point;
import com.github.tartaricacid.touhoulittlemaid.block.BlockGomoku;
import com.github.tartaricacid.touhoulittlemaid.block.BlockWChess;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.block.properties.GomokuPart;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.item.PicnicBasketItemRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.BoardResultRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityCChessRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityGomokuRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityPicnicMatRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityWChessRenderer;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemBoardState;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.network.BoardGameAiResponseMessage;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityBoard;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityCChess;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGomoku;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityPicnicMat;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityWChess;
import com.github.tartaricacid.touhoulittlemaid.util.WChessUtil;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_board_result_smoke",
    name = "Maid board result smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidBoardResultSmoke {

    private static final int WIDTH = 640;
    private static final int HEIGHT = 400;
    private static final String PREFIX = "message.touhou_little_maid.";
    private static final String[] NAMES = { "gomoku-win", "gomoku-lose", "gomoku-draw", "gomoku-reset", "cchess-win",
        "cchess-lose", "cchess-limit", "cchess-repeat", "cchess-reset", "wchess-win", "wchess-lose", "wchess-stalemate",
        "wchess-limit", "wchess-repeat", "wchess-reset" };
    private static final String[] RESULTS = { "gomoku.win", "gomoku.lose", "gomoku.draw", null, "gomoku.win",
        "gomoku.lose", "cchess.move_limit", "cchess.repeat", null, "gomoku.win", "gomoku.lose", "wchess.stalemate",
        "wchess.move_limit", "cchess.repeat", null };
    private final TileEntityBoard[] serverBoards = new TileEntityBoard[3];
    private volatile int requested;
    private volatile int applied = -1;
    private volatile Throwable serverFailure;
    private volatile boolean ready;
    private volatile boolean done;
    private int x;
    private int y;
    private int z;
    private int ticks;
    private int frames;
    private int checks;
    private Language originalLanguage;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (this.done || this.serverFailure != null || event.phase != TickEvent.Phase.END) return;
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            if (world.playerEntities.isEmpty()) return;
            if (!this.ready) {
                EntityPlayer owner = (EntityPlayer) world.playerEntities.get(0);
                if (owner.ticksExisted < 10) return;
                world.getGameRules()
                    .setOrCreateGameRule("doMobSpawning", "false");
                world.getGameRules()
                    .setOrCreateGameRule("doDaylightCycle", "false");
                world.setWorldTime(1000);
                this.x = (int) Math.floor(owner.posX) + 2;
                this.y = (int) Math.floor(owner.posY);
                this.z = (int) Math.floor(owner.posZ);
                Block[] blocks = { ModBlocks.GOMOKU, ModBlocks.CCHESS, ModBlocks.WCHESS };
                for (int i = 0; i < 3; i++) {
                    require(
                        world.setBlock(this.x + i * 4, this.y, this.z, blocks[i], GomokuPart.CENTER.ordinal(), 3),
                        "place authoritative board " + i);
                    this.serverBoards[i] = (TileEntityBoard) world.getTileEntity(this.x + i * 4, this.y, this.z);
                }
                verifySetup(world, (TileEntityGomoku) this.serverBoards[0], (TileEntityCChess) this.serverBoards[1]);
                verifyChat(world, (TileEntityWChess) this.serverBoards[2]);
                this.ready = true;
            }
            if (this.applied == this.requested || this.requested >= NAMES.length) return;
            int index = this.requested;
            TileEntityBoard board = this.serverBoards[game(index)];
            NBTTagCompound tag = new NBTTagCompound();
            board.writeToNBT(tag);
            tag.setInteger("ChessCounter", 20 + index);
            tag.setInteger("Statue", index == 2 ? 2 : index < 2 ? 1 : 0);
            tag.setBoolean("PlayerTurn", index != 1);
            tag.setBoolean("Checkmate", index == 4 || index == 5 || index == 9 || index == 10);
            tag.setBoolean("Stalemate", index == 11);
            tag.setBoolean("MoveNumberLimit", index == 6 || index == 12);
            tag.setBoolean("Repeat", index == 7 || index == 13);
            board.readFromNBT(tag);
            if (board instanceof TileEntityCChess c) c.getChessData().sdPlayer = index == 4 ? 1 : 0;
            if (board instanceof TileEntityWChess w) w.getChessData().sdPlayer = index == 9 ? 1 : 0;
            board.syncToClients();
            this.applied = index;
        } catch (Throwable failure) {
            failure.printStackTrace();
            this.serverFailure = failure;
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (this.done) {
            mc.shutdown();
            return;
        }
        try {
            ++this.ticks;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.limitFramerate = 120;
            mc.gameSettings.renderDistanceChunks = 3;
            if (this.ticks == 40) mc.launchIntegratedServer(
                "BoardResult-" + System.currentTimeMillis(),
                "Board results",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            if (this.serverFailure != null) throw new AssertionError("server settlement fixture", this.serverFailure);
            require(this.ticks < 12000, "native client timeout");
        } catch (Throwable failure) {
            fail(mc, failure);
        }
    }

    @SubscribeEvent
    public void render(TickEvent.RenderTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (!this.ready || mc.theWorld == null || mc.thePlayer == null || ++this.frames < 20) return;
        try {
            int index = this.requested;
            if (this.applied != index) return;
            TileEntityBoard board = (TileEntityBoard) mc.theWorld
                .getTileEntity(this.x + game(index) * 4, this.y, this.z);
            if (board == null || counter(board) != 20 + index) return;
            String actual = BoardResultRenderer.getResultKey(board);
            String expected = RESULTS[index] == null ? null : PREFIX + RESULTS[index];
            require(
                java.util.Objects.equals(actual, expected),
                "authoritative S35 result " + NAMES[index] + " key=" + actual);
            if (this.originalLanguage == null) this.originalLanguage = mc.getLanguageManager()
                .getCurrentLanguage();
            verifyPixels(mc, board, index, "en_US");
            verifyPixels(mc, board, index, "zh_CN");
            System.out.println(
                "MAID_BOARD_RESULT_CASE_PASS name=" + NAMES[index]
                    + " transport=S35 languages=2 counter="
                    + counter(board));
            if (++this.requested < NAMES.length) return;
            setLanguage(mc, this.originalLanguage);
            System.out.println(
                "MAID_BOARD_RESULT_PASS checks=" + this.checks
                    + " cases=15 languages=2 screenshots=24 nativeTesr=true realS35=true chessChat=7");
            finish(mc, "PASS");
        } catch (Throwable failure) {
            fail(mc, failure);
        }
    }

    private void verifyPixels(Minecraft mc, TileEntityBoard board, int index, String language) throws Exception {
        setLanguage(mc, new Language(language, "", "", false));
        String[] lines = BoardResultRenderer.getLines(board);
        if (RESULTS[index] == null) require(lines.length == 0, "reset hides all result lines " + NAMES[index]);
        else {
            require(lines.length == 3, "result/round/reset present " + NAMES[index]);
            for (String line : lines) require(
                !line.contains("message.") && !line.contains("%d") && !line.contains("%s"),
                "resolved language " + language + " " + line);
            require(
                StringUtils.stripControlCodes(lines[1])
                    .contains(String.valueOf(20 + index)),
                "real synchronized counter " + lines[1]);
            require(
                !StringUtils.stripControlCodes(lines[0])
                    .isEmpty(),
                "result text nonempty");
        }
        require(OpenGlHelper.isFramebufferEnabled(), "native framebuffer supported");
        RenderManager.instance.cacheActiveRenderInfo(
            mc.theWorld,
            mc.getTextureManager(),
            mc.fontRenderer,
            mc.thePlayer,
            null,
            mc.gameSettings,
            0);
        float viewY = RenderManager.instance.playerViewY, viewX = RenderManager.instance.playerViewX;
        RenderManager.instance.playerViewY = 180;
        RenderManager.instance.playerViewX = 0;
        int matrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        Framebuffer frame = new Framebuffer(WIDTH, HEIGHT, true);
        try {
            BufferedImage actual = capture(frame, board);
            NBTTagCompound tag = new NBTTagCompound();
            board.writeToNBT(tag);
            tag.setInteger("Statue", 0);
            tag.setBoolean("Checkmate", false);
            tag.setBoolean("Stalemate", false);
            tag.setBoolean("MoveNumberLimit", false);
            tag.setBoolean("Repeat", false);
            TileEntityBoard baseline = fresh(game(index));
            baseline.setWorldObj(mc.theWorld);
            baseline.readFromNBT(tag);
            BufferedImage blank = capture(frame, baseline);
            if (index == 0 && baseline instanceof TileEntityGomoku g) {
                // NBTTagIntArray can share rows with the live board. Allocate independent rows before placing.
                if (language.equals("en_US")) verifyPicnic(frame);
                g.reset();
                g.setChessData(7, 7, Point.BLACK);
                BufferedImage marked = capture(frame, g);
                g.writeToNBT(tag);
                tag.setTag("LatestChessPoint", Point.toTag(Point.NULL));
                g.readFromNBT(tag);
                BufferedImage stone = capture(frame, g);
                require(changedPixels(stone, marked, 310, 270, 20, 16) > 20, "latest move triangle");
                require(changedPixels(blank, stone, 0, 0, WIDTH, HEIGHT) > 0, "near stone visible");
                g.xCoord += 64;
                require(changedPixels(blank, capture(frame, g), 0, 0, WIDTH, HEIGHT) == 0, "far stone hidden");
                System.out.println("MAID_GOMOKU_AXES_PASS facing=4 legacy=4 marker=true far=true");
            }
            int changed = changedPixels(blank, actual, 0, 120, WIDTH, 150);
            require(
                RESULTS[index] == null ? changed == 0 : changed > 70,
                "native TESR result pixels " + NAMES[index] + " " + language + " changed=" + changed);
            if (RESULTS[index] != null) {
                Path images = mc.mcDataDir.toPath()
                    .resolve("screenshots");
                Files.createDirectories(images);
                ImageIO.write(
                    actual,
                    "PNG",
                    images.resolve(String.format("%02d-%s-%s.png", index, NAMES[index], language))
                        .toFile());
            }
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glEnable(GL11.GL_LIGHTING);
            GL11.glDepthMask(true);
            BoardResultRenderer.render(board, -0.5, 0, -0.5);
            require(
                !GL11.glIsEnabled(GL11.GL_BLEND) && GL11.glIsEnabled(GL11.GL_LIGHTING)
                    && GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK),
                "result renderer restores GL state " + NAMES[index]);
            require(GL11.glGetError() == GL11.GL_NO_ERROR, "result renderer has no GL error " + NAMES[index]);
        } finally {
            frame.deleteFramebuffer();
            mc.getFramebuffer()
                .bindFramebuffer(true);
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPopMatrix();
            GL11.glMatrixMode(matrixMode);
            GL11.glPopAttrib();
            RenderManager.instance.playerViewY = viewY;
            RenderManager.instance.playerViewX = viewX;
        }
    }

    private void verifyPicnic(Framebuffer frame) {
        TileEntityPicnicMat mat = new TileEntityPicnicMat();
        TileEntityPicnicMatRenderer renderer = new TileEntityPicnicMatRenderer();
        Runnable draw = () -> {
            GL11.glTranslatef(0, 1, 0);
            GL11.glRotatef(45, 1, 0, 0);
            renderer.renderTileEntityAt(mat, -0.5, 0, -0.5, 0);
        };
        BufferedImage previous = null;
        for (int facing = 0; facing < 4; facing++) {
            mat.blockMetadata = 8 | facing;
            mat.setInventorySlotContents(3, null);
            BufferedImage empty = capture(frame, draw);
            mat.setInventorySlotContents(3, new ItemStack(Items.apple, 1));
            BufferedImage one = capture(frame, draw);
            mat.setInventorySlotContents(3, new ItemStack(Items.apple, 64));
            BufferedImage pile = capture(frame, draw);
            require(changedPixels(empty, one, 0, 0, WIDTH, HEIGHT) > 20, "visible apple " + facing);
            require(changedPixels(one, pile, 0, 0, WIDTH, HEIGHT) > 20, "visible pile " + facing);
            if (previous != null) require(changedPixels(previous, pile, 0, 0, WIDTH, HEIGHT) > 100, "mat turns");
            previous = pile;
        }
        ItemStack basket = new ItemStack(ModItems.PICNIC_BASKET);
        BufferedImage blank = capture(frame, () -> {});
        for (ItemRenderType type : new ItemRenderType[] { ItemRenderType.EQUIPPED, ItemRenderType.EQUIPPED_FIRST_PERSON,
            ItemRenderType.ENTITY }) {
            var itemRenderer = MinecraftForgeClient.getItemRenderer(basket, type);
            require(itemRenderer instanceof PicnicBasketItemRenderer, "basket registration " + type);
            BufferedImage image = capture(frame, () -> {
                GL11.glDisable(GL11.GL_LIGHTING);
                itemRenderer.renderItem(type, basket);
            });
            require(changedPixels(blank, image, 0, 0, WIDTH, HEIGHT) > 100, "basket visible " + type);
        }
        require(GL11.glGetError() == GL11.GL_NO_ERROR, "picnic GL state");
        System.out.println("MAID_PICNIC_RENDER_PASS facings=4 stacks=1,64 basket=3");
    }

    private BufferedImage capture(Framebuffer frame, TileEntityBoard board) {
        TileEntitySpecialRenderer renderer = board instanceof TileEntityGomoku ? new TileEntityGomokuRenderer()
            : board instanceof TileEntityCChess ? new TileEntityCChessRenderer() : new TileEntityWChessRenderer();
        return capture(frame, () -> renderer.renderTileEntityAt(board, -0.5, 0, -0.5, 0));
    }

    private BufferedImage capture(Framebuffer frame, Runnable draw) {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDepthMask(true);
        GL11.glColorMask(true, true, true, true);
        frame.setFramebufferColor(0.18F, 0.20F, 0.23F, 1);
        frame.framebufferClear();
        frame.bindFramebuffer(true);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glLoadIdentity();
        GL11.glOrtho(-3.2, 3.2, -1, 3, -10, 10);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glLoadIdentity();
        GL11.glDisable(GL11.GL_FOG);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1, 1, 1, 1);
        draw.run();
        ByteBuffer pixels = BufferUtils.createByteBuffer(WIDTH * HEIGHT * 4);
        GL11.glReadPixels(0, 0, WIDTH, HEIGHT, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < HEIGHT; y++) for (int x = 0; x < WIDTH; x++) {
            int p = ((HEIGHT - y - 1) * WIDTH + x) * 4;
            image.setRGB(
                x,
                y,
                0xFF000000 | (pixels.get(p) & 255) << 16 | (pixels.get(p + 1) & 255) << 8 | pixels.get(p + 2) & 255);
        }
        return image;
    }

    private void verifySetup(WorldServer world, TileEntityGomoku gomoku, TileEntityCChess chess) {
        CapturePlayer player = new CapturePlayer(world);
        player.capabilities.isCreativeMode = true;
        player.inventory.mainInventory[0] = new ItemStack(Items.stick);
        int[][] expected = { { 4, 4 }, { 10, 4 }, { 10, 10 }, { 4, 10 } };
        for (int turn = 0; turn < 4; turn++) {
            gomoku.setFacingFromYaw(-90 * turn);
            Vec3 seat = gomoku.getMaidSeatPosition();
            require(
                seat.xCoord == gomoku.xCoord + .5D + new double[] { 1.5, 0, -1.5, 0 }[turn]
                    && seat.zCoord == gomoku.zCoord + .5D + new double[] { 0, -1.5, 0, 1.5 }[turn]
                    && seat.yCoord == gomoku.yCoord + .1D,
                "gomoku seat " + turn);
            require(
                ModBlocks.GOMOKU.onBlockActivated(world, gomoku.xCoord, y, z, player, 1, .125F, .1F, .125F)
                    && gomoku.getChessData()[4][4] == Point.BLACK,
                "world-axis placement " + turn);
            NBTTagCompound tag = new NBTTagCompound();
            gomoku.writeToNBT(tag);
            tag.removeTag("WorldAxes");
            TileEntityGomoku saved = new TileEntityGomoku();
            saved.readFromNBT(tag);
            int px = expected[turn][0], pz = expected[turn][1];
            for (int pass = 0; pass < 2; pass++) {
                require(
                    saved.getChessData()[px][pz] == Point.BLACK && saved.getLatestChessPoint()
                        .equals(new Point(px, pz, Point.BLACK)) && saved.getChessCounter() == 1,
                    "legacy world point " + turn + " pass " + pass);
                saved.writeToNBT(tag);
                saved.readFromNBT(tag);
            }
            gomoku.reset();
        }
        gomoku.setFacingFromYaw(0);
        gomoku.setChessData(7, 7, Point.BLACK);
        gomoku.setChessData(8, 7, Point.WHITE);
        String data = BlockGomoku.encodeBoard(gomoku);
        require(world.setBlock(gomoku.xCoord + 1, y, z - 1, ModBlocks.GOMOKU, GomokuPart.RIGHT_UP.ordinal(), 3), "box");
        require(
            ModBlocks.GOMOKU.onBlockActivated(world, gomoku.xCoord + 1, y, z - 1, player, 1, .7F, .1F, .8F),
            "export");
        require(
            player.messages.size() == 1 && data.equals(
                player.messages.get(0)
                    .getUnformattedText())
                && data.equals(BlockGomoku.encodeBoard(gomoku))
                && gomoku.isPlayerTurn(),
            "export without mutation");
        gomoku.reset();
        player.inventory.mainInventory[0] = null;
        chess.getChessData().sdPlayer = 1;
        require(
            world.setBlock(chess.xCoord + 1, y, z + 1, ModBlocks.CCHESS, GomokuPart.RIGHT_DOWN.ordinal(), 3),
            "reset strip");
        require(
            ModBlocks.CCHESS.onBlockActivated(world, chess.xCoord + 1, y, z + 1, player, 1, .8F, .1F, .25F)
                && chess.isPlayerTurn(),
            "reset while waiting without a maid");
    }

    private void verifyTurn(WorldServer world, TileEntityWChess board, EntityMaid maid, EntitySit seat) {
        for (int turn = 0; turn < 4; turn++) {
            board.setFacingFromYaw(90 * turn);
            int dx = new int[] { 0, -1, 0, 1 }[turn];
            int dz = new int[] { 1, 0, -1, 0 }[turn];
            Vec3 pos = board.getMaidSeatPosition();
            Vec3 hit = board.localHit(-dx * .875, -dz * .875);
            int square = WChessUtil.getClickPosition(hit.xCoord, hit.zCoord);
            require(
                pos.yCoord == board.yCoord + .1D && pos.xCoord == board.xCoord + .5 + 2 * dx
                    && pos.zCoord == board.zCoord + .5 + 2 * dz
                    && WChessUtil.isWhite(board.getChessData().squares[square]),
                "black seat and white near side " + turn);
        }
        board.setFacingFromYaw(180);
        EntityPlayer player = (EntityPlayer) world.playerEntities.get(0);
        player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
        maid.setMaidOwner(player);
        Position position = board.getChessData();
        position.fromFen("7k/4p3/8/8/8/8/8/K7 b - - 0 1");
        position.moveNum = 100;
        BoardGameAiResponseMessage reply = new BoardGameAiResponseMessage(
            (byte) 2,
            board.xCoord,
            y,
            z,
            position.toFen(),
            move("e7", "e6"),
            0,
            0,
            0,
            false,
            false);
        maid.mountEntity(null);
        BlockWChess.applyAiMove(board, player, reply);
        require(position.moveNum == 100 && !board.isPlayerTurn(), "unseated reply ignored");
        maid.mountEntity(seat);
        require(board.canPlay(player), "re-seated owner can play");
        require(
            player.getHeldItem() == null && world.getTileEntity(board.xCoord, y, z) == board,
            "empty hand at center");
        require(
            ModBlocks.WCHESS.onBlockActivated(world, board.xCoord, y, z, player, 1, .5F, .1F, .5F),
            "request retry");
        require(
            !ModBlocks.WCHESS.onBlockActivated(world, board.xCoord, y, z, player, 1, .5F, .1F, .5F),
            "retry throttled");
        maid.isSwingInProgress = false;
        BlockWChess.applyAiMove(board, player, reply);
        require(
            board.isPlayerTurn() && maid.isSwingInProgress && position.moveNum == 1 && !board.isMoveNumberLimit(),
            "non-capturing pawn resets clock and ordinary move swings");
        board.reset();
        position.moveNum = 100;
        board.setSelectChessPoint(square("e2"));
        require(
            ModBlocks.WCHESS.onBlockActivated(world, board.xCoord, y, z, player, 1, .625F, .1F, .625F)
                && !board.isPlayerTurn()
                && position.moveNum == 1,
            "player pawn resets clock");
        require(
            ModBlocks.WCHESS.onBlockActivated(world, board.xCoord + 1, y, z, player, 1, .8F, .1F, .5F)
                && board.isPlayerTurn(),
            "reset while AI computes");
        System.out.println("MAID_BOARD_TURN_PASS facing=4 pawn=2 retry=true swing=true export=true reset=2");
    }

    private void verifyChat(WorldServer world, TileEntityWChess board) {
        CapturePlayer owner = new CapturePlayer(world);
        world.playerEntities.add(owner);
        EntityMaid maid = new EntityMaid(world);
        maid.setMaidOwner(owner);
        maid.setPosition(board.xCoord + 2.5, board.yCoord, board.zCoord + 0.5);
        EntitySit seat = new EntitySit(
            world,
            maid.posX,
            maid.posY,
            maid.posZ,
            EntitySit.BOARD_GAME,
            board.xCoord,
            board.yCoord,
            board.zCoord);
        require(
            world.spawnEntityInWorld(maid) && world.spawnEntityInWorld(seat),
            "spawn real maid and seat for chess settlement");
        maid.mountEntity(seat);
        require(board.canPlay(owner), "real seated maid accepts chess settlement player");
        try {
            ItemStack state = new ItemStack(ModItems.WCHESS_BOARD_STATE);
            String fen = "8/8/2k5/8/8/5NB1/4K3/8 w - -";
            for (String data : new String[] { fen, fen + " 0 1", fen + " 0", fen.replace(" w ", " b ") }) {
                board.reset();
                ItemBoardState.setState(state, data, "", "");
                ItemBoardState.apply(state, board, owner);
                require(
                    fen.equals(
                        board.getChessData()
                            .toFen())
                        == (data.equals(fen) || data.equals(fen + " 0 1")),
                    "board-state FEN " + data);
            }
            chat(board, owner, "7k/6Q1/6K1/8/8/8/8/8 b - - 0 1", 0, true, "cchess.win");
            chat(board, owner, "7k/5Q2/6K1/8/8/8/8/8 b - - 0 1", 0, true, "cchess.draw");
            require(!board.isPlayerTurn() && board.isStalemate(), "maid-to-move stalemate before reset click");
            require(
                world.setBlock(
                    board.xCoord + 1,
                    board.yCoord,
                    board.zCoord,
                    ModBlocks.WCHESS,
                    GomokuPart.RIGHT_CENTER.ordinal(),
                    3),
                "place physical reset strip");
            require(
                ModBlocks.WCHESS
                    .onBlockActivated(world, board.xCoord + 1, board.yCoord, board.zCoord, owner, 1, 0.8F, 0.1F, 0.5F),
                "native click resets maid-to-move stalemate");
            require(board.isPlayerTurn() && !board.isStalemate(), "stalemate reset restores playable state");
            chat(board, owner, "8/8/8/8/8/5kq1/8/7K b - - 0 1", move("g3", "g2"), false, "cchess.lose");
            chat(board, owner, "8/8/8/8/8/5kq1/8/7K b - - 0 1", move("g3", "f2"), false, "cchess.draw");
            board.reset();
            board.getChessData()
                .fromFen("7k/8/8/8/8/8/8/K7 b - - 0 1");
            board.getChessData().moveNum = 100;
            applyChat(board, owner, move("h8", "g8"), false, "cchess.draw");
            require(board.isMoveNumberLimit(), "real 100-half-move limit settlement");
            board.reset();
            Position position = board.getChessData();
            position.fromFen("7k/8/8/8/8/8/8/K7 w - - 0 1");
            String[][] cycle = { { "a1", "b1" }, { "h8", "g8" }, { "b1", "a1" }, { "g8", "h8" } };
            for (int i = 0; i < 7; i++)
                require(position.makeMove(move(cycle[i % 4][0], cycle[i % 4][1])), "prepare real repeat move " + i);
            applyChat(board, owner, move("g8", "h8"), false, "cchess.draw");
            require(board.isRepeat(), "real threefold repetition settlement");
            board.reset();
            position = board.getChessData();
            position.fromFen("7k/8/8/8/8/8/8/K7 w - - 0 1");
            for (int i = 0; i < 99; i++)
                require(position.makeMove(move(cycle[i % 4][0], cycle[i % 4][1])), "prepare simultaneous draw " + i);
            applyChat(board, owner, move("g8", "h8"), false, "cchess.draw");
            require(WChessUtil.isRepeat(position) && WChessUtil.reachMoveLimit(position), "both draw conditions");
            NBTTagCompound saved = new NBTTagCompound();
            board.writeToNBT(saved);
            NBTTagCompound packet = ((S35PacketUpdateTileEntity) board.getDescriptionPacket()).func_148857_g();
            for (NBTTagCompound tag : new NBTTagCompound[] { saved, packet }) {
                require(tag.getBoolean("MoveNumberLimit") && !tag.getBoolean("Repeat"), "limit takes priority");
            }
            board.reset();
            verifyTurn(world, board, maid, seat);
            System.out.println(
                "MAID_BOARD_RESULT_CHESS_CHAT_PASS cases=7 win=1 lose=1 stalemate=2 moveLimit=1 repeat=1 both=1");
        } finally {
            world.playerEntities.remove(owner);
            seat.setDead();
            maid.setDead();
            board.reset();
        }
    }

    private void chat(TileEntityWChess board, CapturePlayer player, String fen, int move, boolean maidLost,
        String key) {
        board.reset();
        board.getChessData()
            .fromFen(fen);
        applyChat(board, player, move, maidLost, key);
    }

    private void applyChat(TileEntityWChess board, CapturePlayer player, int move, boolean maidLost, String key) {
        player.messages.clear();
        BoardGameAiResponseMessage response = new BoardGameAiResponseMessage(
            (byte) 2,
            board.xCoord,
            board.yCoord,
            board.zCoord,
            board.getChessData()
                .toFen(),
            move,
            0,
            0,
            0,
            maidLost,
            false);
        BlockWChess.applyAiMove(board, player, response);
        require(
            player.messages.size() == 1 && player.messages.get(0) instanceof ChatComponentTranslation t
                && t.getKey()
                    .equals(PREFIX + key),
            "native chess settlement chat " + key + " actual=" + player.messages);
        BlockWChess.applyAiMove(board, player, response);
        require(player.messages.size() == 1, "terminal response replay cannot duplicate chat " + key);
    }

    private static int move(String from, String to) {
        return Position.MOVE(square(from), square(to));
    }

    private static int square(String value) {
        return Position.COORD_XY(Position.FILE_LEFT + value.charAt(0) - 'a', Position.RANK_TOP + '8' - value.charAt(1));
    }

    private static int game(int index) {
        return index < 4 ? 0 : index < 9 ? 1 : 2;
    }

    private static int counter(TileEntityBoard board) {
        return board instanceof TileEntityGomoku g ? g.getChessCounter()
            : board instanceof TileEntityCChess c ? c.getChessCounter() : ((TileEntityWChess) board).getChessCounter();
    }

    private static TileEntityBoard fresh(int game) {
        return game == 0 ? new TileEntityGomoku() : game == 1 ? new TileEntityCChess() : new TileEntityWChess();
    }

    private static void setLanguage(Minecraft mc, Language language) {
        mc.getLanguageManager()
            .setCurrentLanguage(language);
        mc.getLanguageManager()
            .onResourceManagerReload(mc.getResourceManager());
        mc.fontRenderer.setUnicodeFlag(
            mc.getLanguageManager()
                .isCurrentLocaleUnicode() || mc.gameSettings.forceUnicodeFont);
    }

    private static int changedPixels(BufferedImage a, BufferedImage b, int x, int y, int width, int height) {
        int changed = 0;
        for (int dy = 0; dy < height; dy++)
            for (int dx = 0; dx < width; dx++) if (a.getRGB(x + dx, y + dy) != b.getRGB(x + dx, y + dy)) changed++;
        return changed;
    }

    private void require(boolean value, String note) {
        if (!value) throw new AssertionError(note);
        ++this.checks;
    }

    private void fail(Minecraft mc, Throwable failure) {
        failure.printStackTrace();
        System.err.println("MAID_BOARD_RESULT_FAIL stage=" + this.requested + " " + failure);
        finish(mc, "FAIL");
    }

    private void finish(Minecraft mc, String result) {
        this.done = true;
        try {
            Files.writeString(
                mc.mcDataDir.toPath()
                    .resolve("result.txt"),
                result + "\n",
                StandardCharsets.UTF_8);
        } catch (Exception failure) {
            throw new RuntimeException(failure);
        }
    }

    private static final class CapturePlayer extends FakePlayer {

        private final List<IChatComponent> messages = new ArrayList<>();

        private CapturePlayer(WorldServer world) {
            super(world, new GameProfile(UUID.randomUUID(), "BoardResultOwner"));
        }

        @Override
        public void addChatComponentMessage(IChatComponent message) {
            this.messages.add(message);
        }
    }
}
