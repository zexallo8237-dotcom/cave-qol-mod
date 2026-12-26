package caveqol.client.jei;

import caveqol.client.CaveQol;

/**
 * Misura dei tempi (diagnostica del ritardo all'apertura delle ricette):
 * ogni 5 secondi, se JEI ha chiamato il nostro codice, scrive nel log quante
 * volte e quanto tempo ci è voluto.
 */
public final class JeiTiming {
	private static long subtypeCalls;
	private static long subtypeNanos;
	private static long layoutCalls;
	private static long layoutNanos;
	private static int ticks;

	private JeiTiming() {
	}

	static synchronized void subtype(long nanos) {
		subtypeCalls++;
		subtypeNanos += nanos;
	}

	static synchronized void layout(long nanos) {
		layoutCalls++;
		layoutNanos += nanos;
	}

	public static synchronized void tick() {
		if (++ticks < 100) {
			return;
		}
		ticks = 0;
		if (subtypeCalls == 0 && layoutCalls == 0) {
			return;
		}
		CaveQol.LOGGER.debug("[timing] subtype: {} chiamate, {} ms; layout ricette: {}, {} ms",
			subtypeCalls, subtypeNanos / 1_000_000, layoutCalls, layoutNanos / 1_000_000);
		subtypeCalls = 0;
		subtypeNanos = 0;
		layoutCalls = 0;
		layoutNanos = 0;
	}
}
