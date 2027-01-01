package caveqol.client;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Contenuto di un riquadro. Posizione, cornice, mouse e gruppi li gestisce Dock. */
public abstract class Panel {
	protected static final int HEAD = 25;
	protected static final int TEXT = 24;
	protected static final int WHITE = 0xFFFFFFFF;
	protected static final int GRAY = 0xFFA5A5AF;
	protected static final int YELLOW = 0xFFFFFF55;
	protected static final int GREEN = 0xFF55FF55;

	public static final BoardPanel BOARD = BoardPanel.title();
	public static final BoardPanel MINING = BoardPanel.mining();
	public static final BoardPanel PET = BoardPanel.pet();
	public static final BoardPanel PARTY = BoardPanel.party();
	public static final BoardPanel OBJECTIVES = BoardPanel.objectives();
	public static final PinPanel PIN = new PinPanel();
	public static final QuestPanel COMMISSIONS = QuestPanel.commissions();
	public static final QuestPanel GUILD = QuestPanel.guild();
	public static final QuestPanel SACK = QuestPanel.sack();
	public static final QuestPanel COLLECTIONS = QuestPanel.collections();
	public static final TimersPanel TIMERS = new TimersPanel();
	public static final BonusPanel BONUSES = new BonusPanel();
	public static final MapPanel MAP = new MapPanel();
	public static final GoalsPanel GOALS = new GoalsPanel();
	public static final SessionPanel SESSION = new SessionPanel();
	public static final BotPanel BOT = new BotPanel();
	public static final ClaudePanel CLAUDE = new ClaudePanel();
	/** Dal più in basso al più in alto. */
	static final List<Panel> ALL = List.of(BOARD, MINING, PET, PARTY, OBJECTIVES, PIN, COMMISSIONS, GUILD, SACK, COLLECTIONS, TIMERS, BONUSES, SESSION, GOALS, MAP, BOT, CLAUDE);

	/** Nome in Config.groups. */
	final String id;
	/** Scheda delle impostazioni: lì si vede solo il riquadro della scheda aperta. */
	final int tab;
	/** Misure senza la scala; mentre si disegna, w è la larghezza del gruppo. */
	protected int w;
	protected int h;
	/** Altezza massima (la usa solo il pin). */
	protected int room;
	/** Unito ad altri: deve avere un titolo. */
	protected boolean grouped;
	/** Acceso ma vuoto: in MoveScreen si vede in grigio. */
	boolean ghost;
	/** Il mouse ci sta sopra; mx e my sono la sua posizione dentro al riquadro. */
	protected boolean over;
	protected double mx;
	protected double my;

	/** Dove si vede adesso dentro al gruppo, mentre scorre verso il suo posto (Dock.settle). */
	float off;
	float ox;
	float vw;
	float vh;
	/** Da 0 a 1: sollevato mentre se ne cambia il posto. */
	float lift;

	protected Panel(String id, int tab) {
		this.id = id;
		this.tab = tab;
	}

	/** Colore della striscia a sinistra: quelli delle sezioni della scoreboard; 0 = nessuna. */
	int accent() {
		return switch (id) {
			case "mining" -> 0xFFFFAA00;
			case "pet" -> 0xFFFF55FF;
			case "party" -> 0xFF5555FF;
			case "pin" -> 0xFF55FFFF;
			case "commissions" -> 0xFF55FF55;
			case "guild" -> 0xFFAA00AA;
			case "objectives" -> 0xFFFFFF55;
			case "sack" -> 0xFFC39BFF;
			case "collections" -> 0xFF3FE0B8;
			case "timers" -> 0xFF5C9BFF;
			case "bonuses" -> 0xFFFF9A2E;
			case "map" -> 0xFFC8924A;
			case "session" -> 0xFFFF8A70;
			case "goals" -> 0xFFFF5555;
			case "claude" -> 0xFFE08A5B;
			case "bot" -> 0xFF4FC3A1;
			default -> 0;
		};
	}

	/** Ha il titolo in alto? In Ore UI prende una fascia. */
	boolean headed() {
		return true;
	}

	protected abstract Config.Spot spot();

	/** Prepara le righe e calcola w e h. @return false se non c'è niente da mostrare */
	protected abstract boolean measure(Font font, boolean settings);

	/** Contenuto dentro la cornice, da (0, 0) a (w, h). */
	protected abstract void content(GuiGraphicsExtractor g, Font font, int line);

	/** Clic senza trascinare. */
	protected void clicked(int button) {
	}

	/** Rotella sulle righe. @return false se non c'è niente da scorrere: allora cambia la dimensione */
	protected boolean scrolled(double amount) {
		return false;
	}

	protected abstract void reset();

	static void resetAll() {
		ALL.forEach(Panel::reset);
	}

	/** Icona 16×16 della mod (textures/icon). */
	static void icon(GuiGraphicsExtractor g, String name, int x, int y) {
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "textures/icon/" + name + ".png"), x, y, 0, 0, 16, 16, 16, 16);
	}

	static String clock(long seconds) {
		return seconds >= 3600 ? String.format("%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
				: String.format("%d:%02d", seconds / 60, seconds % 60);
	}

	/** Apre un menu del server, se non è già aperto. */
	static void menu(String title, String command) {
		Screen s = Dock.screen();
		if (s == null || !s.getTitle().getString().equals(title)) {
			command(command);
		}
	}

	/** Comando mandato al server da un clic, non dalle impostazioni. */
	static void command(String command) {
		if (!(Dock.screen() instanceof SettingsScreen || Dock.screen() instanceof LayoutScreen)) {
			Minecraft.getInstance().getConnection().sendCommand(command);
		}
	}
}
