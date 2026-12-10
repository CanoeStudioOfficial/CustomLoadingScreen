package alexiil.mc.mod.load.json;

/** One screen of a multi-screen loading sequence (the top-level {@code sequence} array).
 * <p>
 * This is a plain Gson bean: only the fields below are read. Unknown fields are ignored. */
public class JsonSequenceStep {
    /** The configuration to show for this step, using the same syntax as {@code general.screen_config}. */
    public String config;

    /** {@code "intro"} advances to the next step once the animated logo has finished playing. When omitted the step
     * advances automatically if its configuration contains an animated logo, otherwise it is held until mod loading
     * finishes. */
    public String until;

    /** Optional fixed duration, in seconds, for this step. When greater than zero this takes priority over
     * {@code until}. */
    public double seconds = -1;
}
