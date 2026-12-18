package dev.marso16.stowaway.network;

/** What a request asks the server to do. Plain ints so they travel as one VAR_INT. */
public final class Mode {
	/** Stow matching items into nearby containers. */
	public static final int STOW = 0;
	/** Dry run: which containers would receive items (nothing moves). */
	public static final int PREVIEW = 1;
	/** Put back what the last stow moved. */
	public static final int UNDO = 2;
	/** Top up hotbar and offhand stacks from nearby containers. */
	public static final int RESTOCK = 3;
	/** Stow matching items into the container that is open on screen. */
	public static final int STOW_HERE = 4;

	private Mode() {
	}
}
