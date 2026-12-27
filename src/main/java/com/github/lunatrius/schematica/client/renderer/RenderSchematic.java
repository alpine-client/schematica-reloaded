package com.github.lunatrius.schematica.client.renderer;

import com.github.lunatrius.core.client.renderer.GeometryMasks;
import com.github.lunatrius.core.client.renderer.GeometryTessellator;
import com.github.lunatrius.core.util.math.MBlockPos;
import com.github.lunatrius.core.util.vector.Vector3d;
import com.github.lunatrius.schematica.client.renderer.chunk.SchematicRenderDispatcher;
import com.github.lunatrius.schematica.client.renderer.chunk.VertexArena;
import com.github.lunatrius.schematica.client.renderer.chunk.container.SchematicChunkRenderContainer;
import com.github.lunatrius.schematica.client.renderer.chunk.container.SchematicChunkRenderContainerList;
import com.github.lunatrius.schematica.client.renderer.chunk.container.SchematicChunkRenderContainerVbo;
import com.github.lunatrius.schematica.client.renderer.chunk.overlay.ISchematicRenderChunkFactory;
import com.github.lunatrius.schematica.client.renderer.chunk.overlay.RenderOverlay;
import com.github.lunatrius.schematica.client.renderer.chunk.overlay.RenderOverlayList;
import com.github.lunatrius.schematica.client.renderer.chunk.overlay.RenderOverlayVbo;
import com.github.lunatrius.schematica.client.renderer.chunk.proxy.SchematicRenderChunkList;
import com.github.lunatrius.schematica.client.renderer.chunk.proxy.SchematicRenderChunkVbo;
import com.github.lunatrius.schematica.client.renderer.shader.ShaderProgram;
import com.github.lunatrius.schematica.client.world.SchematicWorld;
import com.github.lunatrius.schematica.config.Configuration;
import com.github.lunatrius.schematica.platform.Platform;
import com.github.lunatrius.schematica.proxy.ClientProxy;
import com.google.common.collect.Lists;
import com.google.common.collect.Sets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import net.minecraft.client.renderer.chunk.CompiledChunk;
import net.minecraft.client.renderer.chunk.RenderChunk;
import net.minecraft.client.renderer.chunk.VisGraph;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.world.World;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.util.vector.Vector3f;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;

@ParametersAreNonnullByDefault
public class RenderSchematic extends RenderGlobal {
    public static final RenderSchematic INSTANCE = new RenderSchematic(Minecraft.getMinecraft());

    public static final int RENDER_DISTANCE = 32;
    public static final int CHUNKS_XZ = (RENDER_DISTANCE + 1) * 2;
    public static final int CHUNKS_Y = 16;
    public static final int CHUNKS = CHUNKS_XZ * CHUNKS_XZ * CHUNKS_Y;
    public static final int PASS = 2;

    private static final EnumFacing[] SIDES = EnumFacing.values();
    /** How long uploading and scheduling sections may take each frame, separately for blocks and overlays. */
    private static final long UPDATE_BUDGET_NANOS = 2_000_000L;

    private static final String[] LAYER_SECTIONS = Arrays.stream(EnumWorldBlockLayer.values()).map(layer -> "render_" + layer).toArray(String[]::new);

    private static final ShaderProgram SHADER_ALPHA = new ShaderProgram("schematica", null, "shaders/alpha.frag");
    private static final Vector3d PLAYER_POSITION_OFFSET = new Vector3d();
    private final Minecraft mc;
    private final Profiler profiler;
    private final RenderManager renderManager;
    private final MBlockPos tmp = new MBlockPos();
    private SchematicWorld world;
    private Set<RenderChunk> chunksToUpdate = Sets.newLinkedHashSet();
    private Set<RenderOverlay> overlaysToUpdate = Sets.newLinkedHashSet();
    private final List<ContainerLocalRenderInformation> renderInfos = Lists.newArrayList();
    /** The sections in {@link #renderInfos} that there is anything to draw for. */
    private final List<ContainerLocalRenderInformation> drawnInfos = Lists.newArrayList();
    private final GpuTimer gpuTimer = new GpuTimer();
    private ViewFrustumOverlay viewFrustum = null;
    /** The overlays of all sections around the player that are part of the schematic. */
    private final List<RenderOverlay> schematicOverlays = Lists.newArrayList();
    private double frustumUpdatePosX = Double.MIN_VALUE;
    private double frustumUpdatePosY = Double.MIN_VALUE;
    private double frustumUpdatePosZ = Double.MIN_VALUE;
    private int frustumUpdatePosChunkX = Integer.MIN_VALUE;
    private int frustumUpdatePosChunkY = Integer.MIN_VALUE;
    private int frustumUpdatePosChunkZ = Integer.MIN_VALUE;
    private double lastViewEntityX = Double.MIN_VALUE;
    private double lastViewEntityY = Double.MIN_VALUE;
    private double lastViewEntityZ = Double.MIN_VALUE;
    private double lastViewEntityPitch = Double.MIN_VALUE;
    private double lastViewEntityYaw = Double.MIN_VALUE;
    private ChunkRenderDispatcher renderDispatcher = null;
    private ChunkRenderDispatcher renderDispatcherOverlay = null;
    private SchematicChunkRenderContainer renderContainer;
    private int renderDistanceChunks = -1;
    private int countEntitiesTotal;
    private int countEntitiesRendered;
    private int countTileEntitiesTotal;
    private int countTileEntitiesRendered;
    private boolean vboEnabled = false;
    private ISchematicRenderChunkFactory renderChunkFactory;
    private double prevRenderSortX;
    private double prevRenderSortY;
    private double prevRenderSortZ;
    private boolean displayListEntitiesDirty = true;
    /** The block that {@link #visibleSides} was calculated for, or null if it has to be calculated again. */
    private BlockPos visibleSidesPos = null;
    private Set<EnumFacing> visibleSides = EnumSet.noneOf(EnumFacing.class);
    private int frameCount = 0;

    public RenderSchematic(final Minecraft minecraft) {
        super(minecraft);
        this.mc = minecraft;
        this.profiler = minecraft.mcProfiler;
        this.renderManager = minecraft.getRenderManager();
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
        GlStateManager.bindTexture(0);
        this.vboEnabled = OpenGlHelper.useVbo();

        if (this.vboEnabled) {
            initVbo();
        } else {
            initList();
        }
    }

    private void initVbo() {
        final VertexArena blockArena = new VertexArena(DefaultVertexFormats.BLOCK.getNextOffset());
        final VertexArena overlayArena = new VertexArena(DefaultVertexFormats.POSITION_COLOR.getNextOffset());
        this.renderContainer = new SchematicChunkRenderContainerVbo(blockArena, overlayArena);
        this.renderChunkFactory = new ISchematicRenderChunkFactory() {
            @Override
            public RenderChunk makeRenderChunk(final World world, final RenderGlobal renderGlobal, final BlockPos pos, final int index) {
                return new SchematicRenderChunkVbo(world, renderGlobal, pos, index, blockArena);
            }

            @Override
            public RenderOverlay makeRenderOverlay(final World world, final RenderGlobal renderGlobal, final BlockPos pos, final int index) {
                return new RenderOverlayVbo(world, renderGlobal, pos, index, overlayArena);
            }
        };
    }

    private void initList() {
        this.renderContainer = new SchematicChunkRenderContainerList();
        this.renderChunkFactory = new ISchematicRenderChunkFactory() {
            @Override
            public RenderChunk makeRenderChunk(final World world, final RenderGlobal renderGlobal, final BlockPos pos, final int index) {
                return new SchematicRenderChunkList(world, renderGlobal, pos, index);
            }

            @Override
            public RenderOverlay makeRenderOverlay(final World world, final RenderGlobal renderGlobal, final BlockPos pos, final int index) {
                return new RenderOverlayList(world, renderGlobal, pos, index);
            }
        };
    }

    @Override
    public void onResourceManagerReload(final IResourceManager resourceManager) {}

    @Override
    public void makeEntityOutlineShader() {}

    @Override
    public void renderEntityOutlineFramebuffer() {}

    @Override
    protected boolean isRenderEntityOutlines() {
        return false;
    }

    @Override
    public void setWorldAndLoadRenderers(@Nullable final WorldClient worldClient) {
        if (worldClient instanceof SchematicWorld) {
            setWorldAndLoadRenderers((SchematicWorld) worldClient);
        } else {
            setWorldAndLoadRenderers(null);
        }
    }

    public void setWorldAndLoadRenderers(@Nullable final SchematicWorld world) {
        if (this.world != null) {
            this.world.removeWorldAccess(this);
        }

        this.frustumUpdatePosX = Double.MIN_VALUE;
        this.frustumUpdatePosY = Double.MIN_VALUE;
        this.frustumUpdatePosZ = Double.MIN_VALUE;
        this.frustumUpdatePosChunkX = Integer.MIN_VALUE;
        this.frustumUpdatePosChunkY = Integer.MIN_VALUE;
        this.frustumUpdatePosChunkZ = Integer.MIN_VALUE;
        this.renderManager.set(world);
        this.world = world;

        if (world != null) {
            world.addWorldAccess(this);
            loadRenderers();
        } else {
            this.chunksToUpdate.clear();
            this.overlaysToUpdate.clear();
            this.renderInfos.clear();
            this.drawnInfos.clear();

            if (this.viewFrustum != null) {
                this.viewFrustum.deleteGlResources();
            }

            this.viewFrustum = null;
            this.schematicOverlays.clear();

            if (this.renderDispatcher != null) {
                this.renderDispatcher.stopChunkUpdates();
            }

            this.renderDispatcher = null;

            if (this.renderDispatcherOverlay != null) {
                this.renderDispatcherOverlay.stopChunkUpdates();
            }

            this.renderDispatcherOverlay = null;
        }
    }

    public void onRenderWorldLast(final float partialTicks) {
        final EntityPlayerSP player = this.mc.thePlayer;
        if (player != null) {
            this.profiler.startSection("schematica");
            ClientProxy.setPlayerData(player, partialTicks);
            final SchematicWorld schematic = ClientProxy.schematic;
            final boolean isRenderingSchematic = schematic != null && schematic.isRendering;

            this.profiler.startSection("schematic");
            if (isRenderingSchematic) {
                GlStateManager.pushMatrix();
                renderSchematic(schematic, partialTicks);
                GlStateManager.popMatrix();
            }

            this.profiler.endStartSection("guide");
            if (ClientProxy.isRenderingGuide || isRenderingSchematic) {
                GlStateManager.pushMatrix();
                renderOverlay(schematic, isRenderingSchematic);
                GlStateManager.popMatrix();
            }

            this.profiler.endSection();
            this.profiler.endSection();
        }
    }

    private void renderSchematic(final SchematicWorld schematic, final float partialTicks) {
        if (this.world != schematic) {
            this.world = schematic;

            loadRenderers();
        }

        PLAYER_POSITION_OFFSET.set(ClientProxy.playerPosition).sub(this.world.position.x, this.world.position.y, this.world.position.z);

        final boolean isAlphaEnabled = OpenGlHelper.shadersSupported && Configuration.rendering.enableAlpha.getValue();
        if (isAlphaEnabled) {
            GL20.glUseProgram(SHADER_ALPHA.getProgram());
            GL20.glUniform1f(GL20.glGetUniformLocation(SHADER_ALPHA.getProgram(), "alpha_multiplier"), Configuration.rendering.alphaModifier.getValue().floatValue());
        }

        renderWorld(partialTicks, isAlphaEnabled);

        if (isAlphaEnabled) {
            GL20.glUseProgram(0);
        }
    }

    private void renderOverlay(final SchematicWorld schematic, final boolean isRenderingSchematic) {
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GL11.glEnable(GL11.GL_LINE_SMOOTH);

        final GeometryTessellator tessellator = GeometryTessellator.getInstance();
        tessellator.setTranslation(-ClientProxy.playerPosition.x, -ClientProxy.playerPosition.y, -ClientProxy.playerPosition.z);
        tessellator.setDelta(Configuration.rendering.blockDelta.getValue());

        if (ClientProxy.isRenderingGuide) {
            tessellator.beginQuads();
            tessellator.drawCuboid(ClientProxy.pointA, GeometryMasks.Quad.ALL, 0x3FBF0000);
            tessellator.drawCuboid(ClientProxy.pointB, GeometryMasks.Quad.ALL, 0x3F0000BF);
            tessellator.draw();
        }

        tessellator.beginLines();
        if (ClientProxy.isRenderingGuide) {
            tessellator.drawCuboid(ClientProxy.pointA, GeometryMasks.Line.ALL, 0x3FBF0000);
            tessellator.drawCuboid(ClientProxy.pointB, GeometryMasks.Line.ALL, 0x3F0000BF);
            tessellator.drawCuboid(ClientProxy.pointMin, ClientProxy.pointMax, GeometryMasks.Line.ALL, 0x7F00BF00);
        }
        if (isRenderingSchematic) {
            this.tmp.set(schematic.position.x + schematic.getWidth() - 1, schematic.position.y + schematic.getHeight() - 1, schematic.position.z + schematic.getLength() - 1);
            tessellator.drawCuboid(schematic.position, this.tmp, GeometryMasks.Line.ALL, 0x7FBF00BF);
        }
        tessellator.draw();

        GlStateManager.depthMask(false);
        // The gap to the blocks below is too small for the depth buffer from further away, so move it closer there too
        GlStateManager.enablePolygonOffset();
        GlStateManager.doPolygonOffset(-1.0f, -4.0f);
        this.gpuTimer.begin(GpuTimer.Pass.OVERLAY, isMeasuring());
        this.renderContainer.renderOverlay();
        this.gpuTimer.end();
        GlStateManager.doPolygonOffset(0.0f, 0.0f);
        GlStateManager.disablePolygonOffset();
        GlStateManager.depthMask(true);

        GL11.glDisable(GL11.GL_LINE_SMOOTH);
        GlStateManager.disableBlend();
        GlStateManager.enableTexture2D();
    }

    private boolean isMeasuring() {
        return this.mc.gameSettings.showDebugInfo && Configuration.debug.showDebugInfo.getValue();
    }

    private void renderWorld(final float partialTicks, final boolean isAlphaEnabled) {
        GlStateManager.enableCull();
        this.profiler.endStartSection("culling");
        final Frustum frustum = new Frustum();
        final Entity entity = this.mc.getRenderViewEntity();

        final double x = PLAYER_POSITION_OFFSET.x;
        final double y = PLAYER_POSITION_OFFSET.y;
        final double z = PLAYER_POSITION_OFFSET.z;
        frustum.setPosition(x, y, z);

        GlStateManager.shadeModel(GL11.GL_SMOOTH);

        this.profiler.endStartSection("prepareterrain");
        this.mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
        RenderHelper.disableStandardItemLighting();

        this.profiler.endStartSection("terrain_setup");
        setupTerrain(entity, partialTicks, frustum, this.frameCount++, isInsideWorld(x, y, z));

        this.profiler.endStartSection("updatechunks");
        updateChunks(System.nanoTime() + UPDATE_BUDGET_NANOS);
        updateDrawnInfos();
        final boolean isMeasuring = isMeasuring();

        this.profiler.endStartSection("terrain");
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        this.gpuTimer.begin(GpuTimer.Pass.SOLID, isMeasuring);
        if (!isAlphaEnabled) {
            // Solid blocks are fully opaque, which is a lot cheaper to draw if the GPU knows about it
            GlStateManager.disableBlend();
            GlStateManager.disableAlpha();
            renderBlockLayer(EnumWorldBlockLayer.SOLID, partialTicks, PASS, entity);
            GlStateManager.enableAlpha();
        }
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        if (isAlphaEnabled) {
            renderBlockLayer(EnumWorldBlockLayer.SOLID, partialTicks, PASS, entity);
        }
        this.gpuTimer.end();
        this.gpuTimer.begin(GpuTimer.Pass.CUTOUT, isMeasuring);
        renderBlockLayer(EnumWorldBlockLayer.CUTOUT_MIPPED, partialTicks, PASS, entity);
        this.mc.getTextureManager().getTexture(TextureMap.locationBlocksTexture).setBlurMipmap(false, false);
        renderBlockLayer(EnumWorldBlockLayer.CUTOUT, partialTicks, PASS, entity);
        this.mc.getTextureManager().getTexture(TextureMap.locationBlocksTexture).restoreLastBlurMipmap();
        this.gpuTimer.end();
        GlStateManager.disableBlend();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.popMatrix();

        GlStateManager.pushMatrix();
        this.profiler.endStartSection("entities");
        RenderHelper.enableStandardItemLighting();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        renderEntities(entity, frustum, partialTicks);
        GlStateManager.disableBlend();
        RenderHelper.disableStandardItemLighting();
        disableLightmap();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.popMatrix();

        GlStateManager.enableCull();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
        this.mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
        GlStateManager.shadeModel(GL11.GL_SMOOTH);

        GlStateManager.depthMask(false);
        GlStateManager.pushMatrix();
        this.profiler.endStartSection("translucent");
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        this.gpuTimer.begin(GpuTimer.Pass.TRANSLUCENT, isMeasuring);
        renderBlockLayer(EnumWorldBlockLayer.TRANSLUCENT, partialTicks, PASS, entity);
        this.gpuTimer.end();
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
        GlStateManager.depthMask(true);

        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.enableCull();
    }

    private boolean isInsideWorld(final double x, final double y, final double z) {
        return x >= -1 && y >= -1 && z >= -1 && x <= this.world.getWidth() && y <= this.world.getHeight() && z <= this.world.getLength();
    }

    private void disableLightmap() {
        GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GlStateManager.disableTexture2D();
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
    }

    public void refresh() {
        loadRenderers();
    }

    @Override
    public void loadRenderers() {
        if (this.world != null) {
            if (this.renderDispatcher == null) {
                this.renderDispatcher = new SchematicRenderDispatcher();
            }

            if (this.renderDispatcherOverlay == null) {
                this.renderDispatcherOverlay = new SchematicRenderDispatcher();
            }

            this.displayListEntitiesDirty = true;
            this.visibleSidesPos = null;
            this.renderDistanceChunks = Configuration.rendering.renderDistance.getValue();
            final boolean vbo = this.vboEnabled;
            this.vboEnabled = OpenGlHelper.useVbo();

            if (vbo && !this.vboEnabled) {
                initList();
            } else if (!vbo && this.vboEnabled) {
                initVbo();
            }

            if (this.viewFrustum != null) {
                this.viewFrustum.deleteGlResources();
            }

            stopChunkUpdates();
            this.viewFrustum = new ViewFrustumOverlay(this.world, this.renderDistanceChunks, this, this.renderChunkFactory);

            final double posX = PLAYER_POSITION_OFFSET.x;
            final double posZ = PLAYER_POSITION_OFFSET.z;
            this.viewFrustum.updateChunkPositions(posX, posZ);
            updateSchematicOverlays();
        }
    }

    @Override
    protected void stopChunkUpdates() {
        this.chunksToUpdate.clear();
        this.overlaysToUpdate.clear();
        this.renderDispatcher.stopChunkUpdates();
        this.renderDispatcherOverlay.stopChunkUpdates();
    }

    @Override
    public void createBindEntityOutlineFbs(final int width, final int height) {}

    @Override
    public void renderEntities(final Entity renderViewEntity, final ICamera camera, final float partialTicks) {
        final int entityPass = 0;

        this.profiler.startSection("prepare");
        TileEntityRendererDispatcher.instance.cacheActiveRenderInfo(this.world, this.mc.getTextureManager(), this.mc.fontRendererObj, renderViewEntity, partialTicks);
        this.renderManager.cacheActiveRenderInfo(this.world, this.mc.fontRendererObj, renderViewEntity, this.mc.pointedEntity, this.mc.gameSettings, partialTicks);

        this.countEntitiesTotal = 0;
        this.countEntitiesRendered = 0;

        this.countTileEntitiesTotal = 0;
        this.countTileEntitiesRendered = 0;

        final double x = PLAYER_POSITION_OFFSET.x;
        final double y = PLAYER_POSITION_OFFSET.y;
        final double z = PLAYER_POSITION_OFFSET.z;

        TileEntityRendererDispatcher.staticPlayerX = x;
        TileEntityRendererDispatcher.staticPlayerY = y;
        TileEntityRendererDispatcher.staticPlayerZ = z;

        TileEntityRendererDispatcher.instance.entityX = x;
        TileEntityRendererDispatcher.instance.entityY = y;
        TileEntityRendererDispatcher.instance.entityZ = z;

        this.renderManager.setRenderPosition(x, y, z);
        this.mc.entityRenderer.enableLightmap();

        this.profiler.endStartSection("blockentities");
        RenderHelper.enableStandardItemLighting();

        Platform.get().beginTileEntityBatch();
        for (final ContainerLocalRenderInformation renderInfo : this.renderInfos) {
            for (final TileEntity tileEntity : renderInfo.renderChunk.getCompiledChunk().getTileEntities()) {
                final AxisAlignedBB renderBB = Platform.get().getRenderBoundingBox(tileEntity);

                this.countTileEntitiesTotal++;
                if (!Platform.get().shouldRenderInPass(tileEntity, entityPass) || !camera.isBoundingBoxInFrustum(renderBB)) {
                    continue;
                }

                if (!this.mc.theWorld.isAirBlock(tileEntity.getPos().add(this.world.position))) {
                    continue;
                }

                TileEntityRendererDispatcher.instance.renderTileEntity(tileEntity, partialTicks, -1);
                this.countTileEntitiesRendered++;
            }
        }
        Platform.get().endTileEntityBatch(entityPass);

        this.mc.entityRenderer.disableLightmap();
        this.profiler.endSection();
    }

    @Override
    public String getDebugInfoRenders() {
        final int total = this.viewFrustum.renderChunks.length;
        final int rendered = getRenderedChunks();
        return String.format("C: %d/%d %sD: %d, %s", rendered, total, this.mc.renderChunksMany ? "(s) " : "", this.renderDistanceChunks, this.renderDispatcher.getDebugInfo());
    }

//    @Override
    protected int getRenderedChunks() {
        int rendered = 0;

        for (final ContainerLocalRenderInformation renderInfo : this.renderInfos) {
            final CompiledChunk compiledChunk = renderInfo.renderChunk.compiledChunk;

            if (compiledChunk != CompiledChunk.DUMMY && !compiledChunk.isEmpty()) {
                rendered++;
            }
        }

        return rendered;
    }

    @Override
    public String getDebugInfoEntities() {
        return String.format("E: %d/%d", this.countEntitiesRendered, this.countEntitiesTotal);
    }

    /** Returns how much is sent to the GPU, and how long it takes to draw it. */
    public String getDebugInfoGpu() {
        return this.renderContainer.getDebugInfo() + ", " + this.gpuTimer.getDebugInfo();
    }

    public String getDebugInfoTileEntities() {
        return String.format("TE: %d/%d", this.countTileEntitiesRendered, this.countTileEntitiesTotal);
    }

    @Override
    public void setupTerrain(final Entity viewEntity, final double partialTicks, final ICamera camera, final int frameCount, final boolean playerSpectator) {
        if (Configuration.rendering.renderDistance.getValue() != this.renderDistanceChunks || this.vboEnabled != OpenGlHelper.useVbo()) {
            loadRenderers();
        }

        this.profiler.startSection("camera");
        final double posX = PLAYER_POSITION_OFFSET.x;
        final double posY = PLAYER_POSITION_OFFSET.y;
        final double posZ = PLAYER_POSITION_OFFSET.z;

        final double deltaX = posX - this.frustumUpdatePosX;
        final double deltaY = posY - this.frustumUpdatePosY;
        final double deltaZ = posZ - this.frustumUpdatePosZ;

        final int chunkCoordX = MathHelper.floor_double(posX) >> 4;
        final int chunkCoordY = MathHelper.floor_double(posY) >> 4;
        final int chunkCoordZ = MathHelper.floor_double(posZ) >> 4;

        if (this.frustumUpdatePosChunkX != chunkCoordX || this.frustumUpdatePosChunkY != chunkCoordY || this.frustumUpdatePosChunkZ != chunkCoordZ || deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ > 16.0) {
            this.frustumUpdatePosX = posX;
            this.frustumUpdatePosY = posY;
            this.frustumUpdatePosZ = posZ;
            this.frustumUpdatePosChunkX = chunkCoordX;
            this.frustumUpdatePosChunkY = chunkCoordY;
            this.frustumUpdatePosChunkZ = chunkCoordZ;
            this.viewFrustum.updateChunkPositions(posX, posZ);
            updateSchematicOverlays();
        }

        this.profiler.endStartSection("renderlistcamera");
        this.renderContainer.initialize(posX, posY, posZ);

        this.profiler.endStartSection("culling");
        final BlockPos posEye = new BlockPos(posX, posY + viewEntity.getEyeHeight(), posZ);
        final RenderChunk renderChunkCurrent = this.viewFrustum.getRenderChunk(posEye);
        final RenderOverlay renderOverlayCurrent = this.viewFrustum.getRenderOverlay(posEye);

        this.displayListEntitiesDirty = this.displayListEntitiesDirty || !this.chunksToUpdate.isEmpty() || posX != this.lastViewEntityX || posY != this.lastViewEntityY || posZ != this.lastViewEntityZ || viewEntity.rotationPitch != this.lastViewEntityPitch || viewEntity.rotationYaw != this.lastViewEntityYaw;
        this.lastViewEntityX = posX;
        this.lastViewEntityY = posY;
        this.lastViewEntityZ = posZ;
        this.lastViewEntityPitch = viewEntity.rotationPitch;
        this.lastViewEntityYaw = viewEntity.rotationYaw;

        this.profiler.endStartSection("update");
        if (this.displayListEntitiesDirty) {
            this.displayListEntitiesDirty = false;
            this.renderInfos.clear();

            final LinkedList<ContainerLocalRenderInformation> renderInfoList = Lists.newLinkedList();
            boolean renderChunksMany = this.mc.renderChunksMany;

            if (renderChunkCurrent == null || isOutsideSchematic(renderChunkCurrent.getPosition())) {
                addEntrySections(renderInfoList, posEye, camera, frameCount);
            } else {
                final ContainerLocalRenderInformation renderInfo = new ContainerLocalRenderInformation(renderChunkCurrent, renderOverlayCurrent, null, 0);
                final Set<EnumFacing> visibleSides = getVisibleSides(posEye);

                boolean add = visibleSides.isEmpty();
                if (visibleSides.size() == 1) {
                    final Vector3f viewVector = getViewVector(viewEntity, partialTicks);
                    final EnumFacing facing = EnumFacing.getFacingFromVector(viewVector.x, viewVector.y, viewVector.z).getOpposite();
                    add = visibleSides.contains(facing);
                }

                if (add && !playerSpectator) {
                    this.renderInfos.add(renderInfo);
                } else {
                    if (playerSpectator && this.world.getBlockState(posEye).getBlock().isOpaqueCube()) {
                        renderChunksMany = false;
                    }

                    renderChunkCurrent.setFrameIndex(frameCount);
                    renderOverlayCurrent.setFrameIndex(frameCount);
                    renderInfoList.add(renderInfo);
                }
            }

            this.profiler.startSection("iteration");
            while (!renderInfoList.isEmpty()) {
                final ContainerLocalRenderInformation renderInfo = renderInfoList.poll();
                final RenderChunk renderChunk = renderInfo.renderChunk;
                this.renderInfos.add(renderInfo);

                for (final EnumFacing side : SIDES) {
                    final RenderChunk neighborRenderChunk = getNeighborRenderChunk(posEye, renderChunk, side);

                    if ((!renderChunksMany || !renderInfo.setFacing.contains(side.getOpposite())) && (!renderChunksMany || renderInfo.canPassTo(side)) && neighborRenderChunk != null && neighborRenderChunk.setFrameIndex(frameCount) && camera.isBoundingBoxInFrustum(neighborRenderChunk.boundingBox)) {
                        final ContainerLocalRenderInformation renderInfoNext = new ContainerLocalRenderInformation(neighborRenderChunk, this.viewFrustum.getRenderOverlay(neighborRenderChunk.getPosition()), side, renderInfo.counter + 1);
                        renderInfoNext.setFacing.addAll(renderInfo.setFacing);
                        renderInfoNext.setFacing.add(side);
                        renderInfoList.add(renderInfoNext);
                    }
                }
            }
            this.profiler.endSection();
        }

        this.profiler.endStartSection("rebuild");
        final Set<RenderChunk> set = this.chunksToUpdate;
        final Set<RenderOverlay> set1 = this.overlaysToUpdate;
        // Sections waiting for an update move to the front if they are visible. Usually there are none
        final boolean hasChunks = !set.isEmpty();
        final boolean hasOverlays = !set1.isEmpty();
        if (hasChunks) {
            this.chunksToUpdate = Sets.newLinkedHashSet();
        }
        if (hasOverlays) {
            this.overlaysToUpdate = Sets.newLinkedHashSet();
        }

        for (final ContainerLocalRenderInformation renderInfo : this.renderInfos) {
            final RenderChunk renderChunk = renderInfo.renderChunk;
            final RenderOverlay renderOverlay = renderInfo.renderOverlay;

            if (renderChunk.isNeedsUpdate() || hasChunks && set.contains(renderChunk)) {
                this.displayListEntitiesDirty = true;

                this.chunksToUpdate.add(renderChunk);
            }

            if (renderOverlay.isNeedsUpdate() || hasOverlays && set1.contains(renderOverlay)) {
                this.displayListEntitiesDirty = true;

                this.overlaysToUpdate.add(renderOverlay);
            }
        }

        if (hasChunks) {
            this.chunksToUpdate.addAll(set);
        }
        if (hasOverlays) {
            this.overlaysToUpdate.addAll(set1);
        }

        if (Configuration.rendering.esp.getValue()) {
            // Tracers lead to blocks that are behind the player or other blocks, so those sections must be updated too
            for (final RenderOverlay renderOverlay : this.schematicOverlays) {
                if (renderOverlay.isNeedsUpdate()) {
                    this.overlaysToUpdate.add(renderOverlay);
                }
            }
        }
        this.profiler.endSection();
    }

    /**
     * Adds the sections through which the schematic can be seen from outside of it.
     * <p>
     * There is nothing around the schematic that could block the view, so this does not have to search for a way there.
     */
    private void addEntrySections(final List<ContainerLocalRenderInformation> renderInfoList, final BlockPos posEye, final ICamera camera, final int frameCount) {
        final int eyeX = posEye.getX() >> 4;
        final int eyeY = posEye.getY() >> 4;
        final int eyeZ = posEye.getZ() >> 4;
        final int lastX = (this.world.getWidth() - 1) >> 4;
        final int lastY = Math.min(this.world.getHeight() - 1, 255) >> 4;
        final int lastZ = (this.world.getLength() - 1) >> 4;

        for (final RenderOverlay renderOverlay : this.schematicOverlays) {
            final BlockPos pos = renderOverlay.getPosition();
            final int x = pos.getX() >> 4;
            final int y = pos.getY() >> 4;
            final int z = pos.getZ() >> 4;

            // The directions in which the view enters the schematic
            final Set<EnumFacing> entries = EnumSet.noneOf(EnumFacing.class);
            if (x == 0 && eyeX < 0) {
                entries.add(EnumFacing.EAST);
            }
            if (x == lastX && eyeX > lastX) {
                entries.add(EnumFacing.WEST);
            }
            if (y == 0 && eyeY < 0) {
                entries.add(EnumFacing.UP);
            }
            if (y == lastY && eyeY > lastY) {
                entries.add(EnumFacing.DOWN);
            }
            if (z == 0 && eyeZ < 0) {
                entries.add(EnumFacing.SOUTH);
            }
            if (z == lastZ && eyeZ > lastZ) {
                entries.add(EnumFacing.NORTH);
            }

            if (entries.isEmpty() || !isInRenderDistance(posEye, pos)) {
                continue;
            }

            final RenderChunk renderChunk = this.viewFrustum.getRenderChunk(pos);
            if (renderChunk != null && camera.isBoundingBoxInFrustum(renderChunk.boundingBox)) {
                renderChunk.setFrameIndex(frameCount);
                final ContainerLocalRenderInformation renderInfo = new ContainerLocalRenderInformation(renderChunk, renderOverlay, null, 0);
                renderInfo.setFacing.addAll(entries);
                renderInfoList.add(renderInfo);
            }
        }

        // Sections are expected to be ordered from front to back
        renderInfoList.sort(Comparator.comparingDouble(renderInfo -> renderInfo.renderChunk.getPosition().distanceSq(posEye.getX() - 8, posEye.getY() - 8, posEye.getZ() - 8)));
    }

    private void updateDrawnInfos() {
        this.drawnInfos.clear();
        for (final ContainerLocalRenderInformation renderInfo : this.renderInfos) {
            if (!renderInfo.renderChunk.getCompiledChunk().isEmpty()
                    || renderInfo.renderOverlay != null && !renderInfo.renderOverlay.getCompiledChunk().isEmpty()) {
                this.drawnInfos.add(renderInfo);
            }
        }
    }

    private void updateSchematicOverlays() {
        this.schematicOverlays.clear();
        for (final RenderOverlay renderOverlay : this.viewFrustum.renderOverlays) {
            if (!isOutsideSchematic(renderOverlay.getPosition())) {
                this.schematicOverlays.add(renderOverlay);
            }
        }
    }

    /** Returns the overlays of all schematic sections around the player, which may be empty or not compiled yet. */
    public List<RenderOverlay> getSchematicOverlays() {
        return this.schematicOverlays;
    }

    private boolean isOutsideSchematic(final BlockPos sectionPos) {
        final int x = sectionPos.getX();
        final int y = sectionPos.getY();
        final int z = sectionPos.getZ();
        return x < 0 || y < 0 || z < 0 || x >= this.world.getWidth() || y >= this.world.getHeight() || z >= this.world.getLength();
    }

    /** Returns the sides of the section that can be seen from a block in it. The result must not be modified. */
    private Set<EnumFacing> getVisibleSides(final BlockPos pos) {
        if (!pos.equals(this.visibleSidesPos)) {
            this.visibleSides = calculateVisibleSides(pos);
            this.visibleSidesPos = pos;
        }

        return this.visibleSides;
    }

    private Set<EnumFacing> calculateVisibleSides(final BlockPos pos) {
        final VisGraph visgraph = new VisGraph();
        final BlockPos posChunk = new BlockPos(pos.getX() & ~0xF, pos.getY() & ~0xF, pos.getZ() & ~0xF);

        for (final BlockPos.MutableBlockPos mutableBlockPos : BlockPos.getAllInBoxMutable(posChunk, posChunk.add(15, 15, 15))) {
            if (this.world.getBlockState(mutableBlockPos).getBlock().isOpaqueCube()) {
                visgraph.func_178606_a(mutableBlockPos);
            }
        }

        return visgraph.func_178609_b(pos);
    }

    /** Returns the next section of the schematic on the given side, or null if there is none in range. */
    private RenderChunk getNeighborRenderChunk(final BlockPos posEye, final RenderChunk renderChunkBase, final EnumFacing side) {
        final BlockPos offset = renderChunkBase.getBlockPosOffset16(side);
        if (offset.getY() >= 256 || isOutsideSchematic(offset) || !isInRenderDistance(posEye, offset)) {
            return null;
        }

        return this.viewFrustum.getRenderChunk(offset);
    }

    private boolean isInRenderDistance(final BlockPos posEye, final BlockPos sectionPos) {
        final int distance = this.renderDistanceChunks * 16;
        return MathHelper.abs(posEye.getX() - sectionPos.getX()) <= distance && MathHelper.abs(posEye.getZ() - sectionPos.getZ()) <= distance;
    }

    @Override
    protected Vector3f getViewVector(final Entity entity, final double partialTicks) {
        return super.getViewVector(entity, partialTicks);
    }

    @Override
    public int renderBlockLayer(final EnumWorldBlockLayer layer, final double partialTicks, final int pass, final Entity entity) {
        RenderHelper.disableStandardItemLighting();

        if (layer == EnumWorldBlockLayer.TRANSLUCENT) {
            this.profiler.startSection("translucent_sort");
            final double posX = PLAYER_POSITION_OFFSET.x;
            final double posY = PLAYER_POSITION_OFFSET.y;
            final double posZ = PLAYER_POSITION_OFFSET.z;

            final double deltaX = posX - this.prevRenderSortX;
            final double deltaY = posY - this.prevRenderSortY;
            final double deltaZ = posZ - this.prevRenderSortZ;

            if (deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ > 1.0) {
                this.prevRenderSortX = posX;
                this.prevRenderSortY = posY;
                this.prevRenderSortZ = posZ;
                int chunkCount = 0;
                int overlayCount = 0;

                for (final ContainerLocalRenderInformation renderInfo : this.renderInfos) {
                    if (renderInfo.renderChunk.compiledChunk.isLayerStarted(layer) && chunkCount++ < 15) {
                        this.renderDispatcher.updateTransparencyLater(renderInfo.renderChunk);
                    }

                    // Overlays without a state did not have to be sorted in the first place
                    if (renderInfo.renderOverlay.compiledChunk.getState() != null && overlayCount++ < 15) {
                        this.renderDispatcherOverlay.updateTransparencyLater(renderInfo.renderOverlay);
                    }
                }
            }

            this.profiler.endSection();
        }

        this.profiler.startSection("filterempty");
        int count = 0;
        final boolean isTranslucent = layer == EnumWorldBlockLayer.TRANSLUCENT;
        final int start = isTranslucent ? this.drawnInfos.size() - 1 : 0;
        final int end = isTranslucent ? -1 : this.drawnInfos.size();
        final int step = isTranslucent ? -1 : 1;

        for (int index = start; index != end; index += step) {
            final ContainerLocalRenderInformation renderInfo = this.drawnInfos.get(index);
            final RenderChunk renderChunk = renderInfo.renderChunk;
            final RenderOverlay renderOverlay = renderInfo.renderOverlay;

            if (!renderChunk.getCompiledChunk().isLayerEmpty(layer)) {
                count++;
                this.renderContainer.addRenderChunk(renderChunk, layer);
            }

            if (isTranslucent && renderOverlay != null && !renderOverlay.getCompiledChunk().isLayerEmpty(layer)) {
                count++;
                this.renderContainer.addRenderOverlay(renderOverlay);
            }
        }

        this.profiler.endStartSection(LAYER_SECTIONS[layer.ordinal()]);
        renderBlockLayer(layer);
        this.profiler.endSection();

        return count;
    }

    private void renderBlockLayer(final EnumWorldBlockLayer layer) {
        this.mc.entityRenderer.enableLightmap();

        this.renderContainer.renderChunkLayer(layer);

        this.mc.entityRenderer.disableLightmap();
    }

    @Override
    public void updateClouds() {
    }

    @Override
    public void renderSky(final float partialTicks, final int pass) {
    }

    @Override
    public void renderClouds(final float partialTicks, final int pass) {
    }

    @Override
    public boolean hasCloudFog(final double x, final double y, final double z, final float partialTicks) {
        return false;
    }

    @Override
    public void updateChunks(final long finishTimeNano) {
        this.displayListEntitiesDirty |= this.renderDispatcher.runChunkUploads(finishTimeNano);

        final Iterator<RenderChunk> chunkIterator = this.chunksToUpdate.iterator();
        while (chunkIterator.hasNext()) {
            final RenderChunk renderChunk = chunkIterator.next();
            if (!this.renderDispatcher.updateChunkLater(renderChunk)) {
                break;
            }

            renderChunk.setNeedsUpdate(false);
            chunkIterator.remove();

            final long diff = finishTimeNano - System.nanoTime();
            if (diff < 0L) {
                break;
            }
        }

        final long overlayFinishTimeNano = System.nanoTime() + UPDATE_BUDGET_NANOS;
        this.displayListEntitiesDirty |= this.renderDispatcherOverlay.runChunkUploads(overlayFinishTimeNano);

        final Iterator<RenderOverlay> overlayIterator = this.overlaysToUpdate.iterator();
        while (overlayIterator.hasNext()) {
            final RenderOverlay renderOverlay = overlayIterator.next();
            if (!this.renderDispatcherOverlay.updateChunkLater(renderOverlay)) {
                break;
            }

            renderOverlay.setNeedsUpdate(false);
            overlayIterator.remove();

            final long diff = overlayFinishTimeNano - System.nanoTime();
            if (diff < 0L) {
                break;
            }
        }
    }

    @Override
    public void renderWorldBorder(final Entity entity, final float partialTicks) {}

    @Override
    public void drawBlockDamageTexture(final Tessellator tessellator, final WorldRenderer buffer, final Entity entity, final float partialTicks) {}

    @Override
    public void drawSelectionBox(final EntityPlayer player, final MovingObjectPosition rayTraceResult, final int execute, final float partialTicks) {}

    @Override
    public void markBlockForUpdate(final BlockPos pos) {
        final int x = pos.getX();
        final int y = pos.getY();
        final int z = pos.getZ();
        markBlocksForUpdate(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
    }

    @Override
    public void notifyLightSet(final BlockPos pos) {
        final int x = pos.getX();
        final int y = pos.getY();
        final int z = pos.getZ();
        markBlocksForUpdate(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
    }

    @Override
    public void markBlockRangeForRenderUpdate(final int x1, final int y1, final int z1, final int x2, final int y2, final int z2) {
        markBlocksForUpdate(x1 - 1, y1 - 1, z1 - 1, x2 + 1, y2 + 1, z2 + 1);
    }

    private void markBlocksForUpdate(final int x1, final int y1, final int z1, final int x2, final int y2, final int z2) {
        if (this.world == null) {
            return;
        }

        this.visibleSidesPos = null;

        final MBlockPos position = this.world.position;
        this.viewFrustum.markBlocksForUpdate(x1 - position.x, y1 - position.y, z1 - position.z, x2 - position.x, y2 - position.y, z2 - position.z);
    }

    @Override
    public void playRecord(final String recordName, final BlockPos blockPosIn) {}

    @Override
    public void playSound(final String soundName, final double x, final double y, final double z, final float volume, final float pitch) {}

    @Override
    public void playSoundToNearExcept(final EntityPlayer except, final String soundName, final double x, final double y, final double z, final float volume, final float pitch) {}

    @Override
    public void spawnParticle(final int particleID, final boolean ignoreRange, final double x, final double y, final double z, final double xOffset, final double yOffset, final double zOffset, final int... parameters) {}

    @Override
    public void onEntityAdded(final Entity entity) {}

    @Override
    public void onEntityRemoved(final Entity entity) {}

    @Override
    public void deleteAllDisplayLists() {}

    @Override
    public void broadcastSound(final int soundID, final BlockPos pos, final int data) {}

    @Override
    public void playAuxSFX(final EntityPlayer player, final int sfxType, final BlockPos blockPosIn, final int data) {}

    @Override
    public void sendBlockBreakProgress(final int breakerId, final BlockPos pos, final int progress) {}

    @Override
    public void setDisplayListEntitiesDirty() {
        this.displayListEntitiesDirty = true;
    }

    @Override
    public void updateTileEntities(final Collection<TileEntity> tileEntitiesToRemove, final Collection<TileEntity> tileEntitiesToAdd) {}

    class ContainerLocalRenderInformation {
        final RenderChunk renderChunk;
        final RenderOverlay renderOverlay;
        final EnumFacing facing;
        final Set<EnumFacing> setFacing;
        final int counter;

        ContainerLocalRenderInformation(final RenderChunk renderChunk, final RenderOverlay renderOverlay, final EnumFacing facing, final int counter) {
            this.setFacing = EnumSet.noneOf(EnumFacing.class);
            this.renderChunk = renderChunk;
            this.renderOverlay = renderOverlay;
            this.facing = facing;
            this.counter = counter;
        }

        /** Returns whether the given side can be seen through this section from where it was entered. */
        boolean canPassTo(final EnumFacing side) {
            if (this.facing != null) {
                return this.renderChunk.getCompiledChunk().isVisible(this.facing.getOpposite(), side);
            }

            // Either the player is in this section, or it can be entered from multiple sides
            for (final EnumFacing entry : this.setFacing) {
                if (this.renderChunk.getCompiledChunk().isVisible(entry.getOpposite(), side)) {
                    return true;
                }
            }

            return this.setFacing.isEmpty();
        }
    }
}
