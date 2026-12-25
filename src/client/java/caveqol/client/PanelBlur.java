package caveqol.client;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;

/**
 * Sfoca solo la parte di mondo dietro al riquadro. Prima che il gioco disegni
 * l'interfaccia si copia lo schermo (GuiRendererMixin), poi il riquadro
 * disegna un rettangolo con lo shader panel_blur, che legge quella copia.
 */
public final class PanelBlur {
	/** Sfocatura al 100%, in pixel dell'interfaccia. */
	private static final float MAX_SIGMA = 6f;
	private static final Map<Integer, RenderPipeline> PIPELINES = new HashMap<>();
	private static GpuTexture copy;
	private static GpuTextureView view;
	private static boolean wanted;
	private static boolean broken;

	private PanelBlur() {
	}

	/** Chiamata mentre si prepara l'interfaccia. x0..y1 nelle coordinate attuali di g. */
	public static void draw(GuiGraphicsExtractor g, int percent, int x0, int y0, int x1, int y1) {
		if (percent <= 0 || broken) {
			return;
		}
		try {
			prepare();
			float sigma = percent / 100f * MAX_SIGMA * Minecraft.getInstance().getWindow().getGuiScale();
			RenderPipeline pipeline = PIPELINES.computeIfAbsent(Math.max(1, Math.round(sigma * 2)), PanelBlur::pipeline);
			g.fill(pipeline, TextureSetup.singleTexture(view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)), x0, y0, x1, y1);
			wanted = true;
		} catch (RuntimeException e) {
			broken = true;
			CaveQol.LOGGER.error("Sfocatura del riquadro non disponibile, resta spenta", e);
		}
	}

	private static RenderPipeline pipeline(int doubleSigma) {
		return RenderPipeline.builder()
				.withLocation(Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "pipeline/panel_blur_" + doubleSigma))
				.withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
				.withBindGroupLayout(BindGroupLayouts.SAMPLER0)
				.withVertexShader("core/gui")
				.withFragmentShader(Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "core/panel_blur"))
				.withShaderDefine("SIGMA", doubleSigma / 2f)
				.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
				.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
				.withPrimitiveTopology(PrimitiveTopology.QUADS)
				.build();
	}

	private static void prepare() {
		RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		if (copy != null && copy.getWidth(0) == main.width && copy.getHeight(0) == main.height) {
			return;
		}
		if (copy != null) {
			view.close();
			copy.close();
		}
		copy = RenderSystem.getDevice().createTexture("caveqol panel blur", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
				main.getColorTexture().getFormat(), main.width, main.height, 1, 1);
		view = RenderSystem.getDevice().createTextureView(copy);
	}

	/** Appena prima che l'interfaccia venga disegnata: sullo schermo c'è solo il mondo. */
	public static void beforeGui() {
		if (!wanted) {
			return;
		}
		wanted = false;
		RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		if (copy != null && copy.getWidth(0) == main.width && copy.getHeight(0) == main.height) {
			RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(main.getColorTexture(), copy, 0, 0, 0, 0, 0, main.width, main.height);
		}
	}
}
