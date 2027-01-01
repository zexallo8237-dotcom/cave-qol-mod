"""Ricava i sorgenti per Minecraft 1.21.11 da quelli della mod principale (26.2).

    python port.py        riscrive src/ partendo da ../src, poi: gradlew build

Le modifiche si fanno SEMPRE nella mod principale: src/ qui viene riscritta ogni volta.
Se un pezzo nuovo non compila qui, si aggiunge una sostituzione in ALL (vale per tutti i
file) o in FILES (un file solo; il testo cercato deve esserci, altrimenti si ferma).
"""
import os, re, shutil

HERE = os.path.dirname(os.path.abspath(__file__))
MAIN = os.path.join(HERE, '..')

ALL = [
    # interfaccia
    (r'\bGuiGraphicsExtractor\b', 'GuiGraphics'),
    (r'\bg\.text\(', 'g.drawString('), (r'\bg\.centeredText\(', 'g.drawCenteredString('),
    (r'\bg\.item\(', 'g.renderItem('), (r'\bg\.itemDecorations\(', 'g.renderItemDecorations('),
    (r'\bg\.outline\(', 'g.renderOutline('), (r'\bg\.entity\(', 'g.submitEntityRenderState('),
    (r'\bextractDeferredElements\(IIF\)V', 'renderDeferredElements()V'),
    (r'\bextractRenderStateWithTooltipAndSubtitles\b', 'renderWithTooltipAndSubtitles'),
    (r'\bextractBackground\(', 'renderBackground('),
    (r'\bextractRenderState\((?=GuiGraphics |g, )', 'render('),
    (r'\bextractSlots\b', 'renderSlots'),
    (r'\bextractSlotHighlight(Back|Front)\b', r'renderSlotHighlight\1'),
    (r'\bextractSlot\(', 'renderSlot('),
    (r'\bg\.textWithWordWrap\(', 'g.drawWordWrap('),
    (r'\bextractEntityInInventoryFollowsMouse\b', 'renderEntityInInventoryFollowsMouse'),
    (r'\.gui\.setScreen\(', '.setScreen('), (r'\.gui\.screen\(\)', '.screen'), (r'\.gui\.hud\b', '.gui'),
    (r'\bgameRenderer\.mainRenderTarget\(\)', 'getMainRenderTarget()'),
    (r'\baddClientSystemMessage\(', 'addMessage('),
    # nomi cambiati
    (r'\bContainerInput\b', 'ClickType'), (r'\bhandleContainerInput\b', 'handleInventoryMouseClick'),
    (r'client\.renderer\.state\.level\.', 'client.renderer.state.'),
    (r'client/renderer/state/level/', 'client/renderer/state/'),
    (r'\bworld\.entity\.EntityTypes\b', 'world.entity.EntityType'),
    # Fabric API
    (r'client\.keymapping\.v1\.KeyMappingHelper', 'client.keybinding.v1.KeyBindingHelper'),
    (r'\bKeyMappingHelper\.registerKeyMapping\b', 'KeyBindingHelper.registerKeyBinding'),
    (r'\bClientCommands\b', 'ClientCommandManager'), (r'\bbeforeExtract\(', 'beforeRender('),
    (r'rendering\.v1\.level\.LevelRender', 'rendering.v1.world.WorldRender'),
    (r'\bLevelRender(Context|Events)\b', r'WorldRender\1'),
    (r'\bPayloadTypeRegistry\.clientboundPlay\(', 'PayloadTypeRegistry.playS2C('), (r'\bPayloadTypeRegistry\.serverboundPlay\(', 'PayloadTypeRegistry.playC2S('),
]

FILES = {
    'MobKill.java': [
        ('WorldRenderEvents.COLLECT_SUBMITS', 'WorldRenderEvents.BEFORE_ENTITIES'),
        ('context.levelState()', 'context.worldState()'), ('context.poseStack()', 'context.matrices()'),
        ('context.submitNodeCollector()', 'context.commandQueue()'),
        ('import net.minecraft.util.LightCoordsUtil;', 'import net.minecraft.client.renderer.LevelRenderer;'),
        ('LightCoordsUtil.getLightCoords(', 'LevelRenderer.getLightColor('),
    ],
    'BossFx.java': [
        ('WorldRenderEvents.COLLECT_SUBMITS', 'WorldRenderEvents.BEFORE_ENTITIES'),
        ('context.levelState()', 'context.worldState()'), ('context.poseStack()', 'context.matrices()'),
        ('context.submitNodeCollector()', 'context.commandQueue()'),
    ],
    'Trails.java': [
        ('WorldRenderEvents.COLLECT_SUBMITS', 'WorldRenderEvents.BEFORE_ENTITIES'),
        ('context.levelState()', 'context.worldState()'), ('context.poseStack()', 'context.matrices()'),
        ('context.submitNodeCollector()', 'context.commandQueue()'),
    ],
    'VaultScreen.java': [
        ('g.fakeItem(', 'g.renderFakeItem('), ('extractLabels(', 'renderLabels('), ('extractTooltip(', 'renderTooltip('),
        ('''	/** Per JEI: pulsanti e slot delle sack. */''', '''	@Override
	protected void renderBg(GuiGraphics g, float delta, int mouseX, int mouseY) {
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		super.render(g, mouseX, mouseY, delta);
		renderTooltip(g, mouseX, mouseY);
	}

	/** Per JEI: pulsanti e slot delle sack. */'''),
    ],
    'ChestScreen.java': [
        ('extractLabels(', 'renderLabels('),
        ('''	/** Il titolo è già nella fascia in alto. */''', '''	@Override
	protected void renderBg(GuiGraphics g, float delta, int mouseX, int mouseY) {
	}

	/** Il titolo è già nella fascia in alto. */'''),
        ('		super.render(g, mouseX, mouseY, delta);\n', '		super.render(g, mouseX, mouseY, delta);\n		renderTooltip(g, mouseX, mouseY);\n'),
    ],
    'Dock.java': [('net.minecraft.client.gui.components.ChatComponent.DisplayMode.FOREGROUND', 'true')],
    'MobBars.java': [
        ('''			CameraRenderState c = renderer.gameRenderState().levelRenderState.cameraRenderState;
''', '''			CameraRenderState c = renderer.getLevelRenderState().cameraRenderState;
			float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
			var eye = renderer.getMainCamera();
			Matrix4f projection = renderer.getProjectionMatrix(((GameRendererAccessor) renderer).caveqol$fov(eye, partial, true));
'''),
        ('caveqol$bobHurt(c, bob)', 'caveqol$bobHurt(bob, partial)'), ('caveqol$bobView(c, bob)', 'caveqol$bobView(bob, partial)'),
        ('new Matrix4f(c.projectionMatrix)', 'new Matrix4f(projection)'),
        ('.mul(c.viewRotationMatrix)', '.rotate(new org.joml.Quaternionf(eye.rotation()).conjugate())'),
        ('c.projectionMatrix.m11()', 'projection.m11()'),
    ],
    'mixin/GameRendererAccessor.java': [
        ('caveqol$bobHurt(CameraRenderState camera, PoseStack pose)', 'caveqol$bobHurt(PoseStack pose, float partial)'),
        ('caveqol$bobView(CameraRenderState camera, PoseStack pose);', 'caveqol$bobView(PoseStack pose, float partial);\n\n	@Invoker("getFov")\n	float caveqol$fov(net.minecraft.client.Camera camera, float partial, boolean useSetting);'),
        ('import net.minecraft.client.renderer.state.CameraRenderState;\n', ''),
    ],
    'mixin/BossHealthOverlayMixin.java': [('extractBar', 'drawBar'), ('method = "extractRenderState"', 'method = "render"')],
    'mixin/HudMixin.java': [
        ('import net.minecraft.client.gui.Hud;', 'import net.minecraft.client.gui.Gui;'), ('@Mixin(Hud.class)', '@Mixin(Gui.class)'),
        ('method = "extractRenderState"', 'method = "render"'),
    ],
    'mixin/EntityRendererMixin.java': [
        ('extractNameTags(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;FDD)V',
         'extractRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V'),
        ('float partial, double a, double b, CallbackInfo', 'float partial, CallbackInfo'),
    ],
    'PanelBlur.java': [
        ('import com.mojang.blaze3d.PrimitiveTopology;\n', ''), ('import com.mojang.blaze3d.pipeline.ColorTargetState;\n', ''),
        ('import com.mojang.blaze3d.vertex.DefaultVertexFormat;\n', 'import com.mojang.blaze3d.shaders.UniformType;\nimport com.mojang.blaze3d.vertex.DefaultVertexFormat;\nimport com.mojang.blaze3d.vertex.VertexFormat;\n'),
        ('import net.minecraft.client.renderer.BindGroupLayouts;\n', ''),
        ('.withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)', '.withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)\n				.withUniform("Projection", UniformType.UNIFORM_BUFFER)'),
        ('.withBindGroupLayout(BindGroupLayouts.SAMPLER0)', '.withSampler("Sampler0")'),
        ('.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))', '.withBlend(BlendFunction.TRANSLUCENT)\n				.withDepthTestFunction(com.mojang.blaze3d.platform.DepthTestFunction.LEQUAL_DEPTH_TEST)'),
        ('.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)\n				.withPrimitiveTopology(PrimitiveTopology.QUADS)', '.withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)'),
    ],
    'mixin/InventoryScreenMixin.java': [('method = "extractBackground"', 'method = "renderBg"'), ('method = "extractLabels"', 'method = "renderLabels"')],
    'mixin/ContainerScreenMixin.java': [('method = "extractBackground"', 'method = "renderBg"')],
    'mixin/AbstractContainerScreenMixin.java': [('method = "extractLabels"', 'method = "renderLabels"'), ('method = "extractSlot"', 'method = "renderSlot"')],
    'JeiLink.java': [('(!enabled ? textures.getButtonDisabled() : over ? textures.getButtonHighlight() : textures.getButtonEnabled())', 'textures.getButtonBackground(enabled, over, false)')],
    'fabric.mod.json': [('"minecraft": "~26.2"', '"minecraft": "1.21.11"'), ('"java": ">=25"', '"java": ">=21"'),
                        ('"fabricloader": ">=0.20.1"', '"fabricloader": ">=0.18.4"'), ('"jei": ">=30.42.0"', '"jei": ">=27.55.0"')],
    # aggiornamenti: riga e jar diversi da quelli della 26.2 (qol_update.sk, publish_mod.py)
    'PinData.java': [('case "update" ->', 'case "update11" ->')],
    'Updater.java': [('https://www.dropbox.com/scl/fi/tpcj6b31bsmkn6i76j04d/Cave-QoL.jar?rlkey=yk2pxeh5tozlx32gf1slqlhir&dl=1',
                      'https://github.com/zexallo8237-dotcom/cave-qol-mod/releases/latest/download/caveqol-mc1.21.11.jar'),
                     ('Link fisso del jar in Dropbox (tools/publish_mod.py ci mette la versione nuova)', 'Link fisso: il jar 1.21.11 della release più recente'),
                     ('"caveqol-" + version + ".jar"', '"caveqol-mc1.21.11-" + version + ".jar"')],
    'JeiRecipes.java': [('"30.42.0"', '"27.55.0"')],
    'caveqol.client.mixins.json': [('JAVA_25', 'JAVA_21')],
}


def main():
    src = os.path.join(HERE, 'src')
    shutil.rmtree(src, ignore_errors=True)
    shutil.copytree(os.path.join(MAIN, 'src'), src)
    left = dict(FILES)
    for d, _, names in os.walk(src):
        for n in names:
            p = os.path.join(d, n)
            if not n.endswith(('.java', '.json')):
                continue
            with open(p, encoding='utf-8') as f:
                s = f.read()
            if n.endswith('.java'):
                for a, b in ALL:
                    s = re.sub(a, b, s)
            rel = next((k for k in FILES if p.replace(os.sep, '/').endswith('/' + k)), None)
            for a, b in left.pop(rel, []) if rel else []:
                if a not in s:
                    raise SystemExit('%s: non trovo\n%s' % (rel, a))
                s = s.replace(a, b)
            with open(p, 'w', encoding='utf-8', newline='\n') as f:
                f.write(s)
    if left:
        raise SystemExit('file mancanti: %s' % list(left))
    with open(os.path.join(MAIN, 'gradle.properties'), encoding='utf-8') as f:
        version = re.search(r'^version=(.+)$', f.read(), re.M).group(1).strip()
    p = os.path.join(HERE, 'gradle.properties')
    with open(p, encoding='utf-8') as f:
        s = f.read()
    with open(p, 'w', encoding='utf-8', newline='\n') as f:
        f.write(re.sub(r'(?m)^version=.*$', 'version=' + version, s))
    print('sorgenti per la 1.21.11 pronti, versione', version)


main()
