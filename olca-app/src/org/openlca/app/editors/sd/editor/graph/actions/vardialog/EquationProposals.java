package org.openlca.app.editors.sd.editor.graph.actions.vardialog;

import org.eclipse.jface.bindings.keys.KeyStroke;
import org.eclipse.jface.fieldassist.ContentProposalAdapter;
import org.eclipse.jface.fieldassist.IContentProposal;
import org.eclipse.jface.fieldassist.IContentProposalProvider;
import org.eclipse.jface.fieldassist.IControlContentAdapter;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.events.VerifyEvent;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Control;
import org.openlca.sd.eqn.EqnProposal;
import org.openlca.sd.model.SdModel;
import org.openlca.sd.model.Var;

/// Adds completion proposals to a text field with an equation. The proposals
/// are shown while typing or when pressing `Ctrl + Space`.
final class EquationProposals implements IContentProposalProvider {

	private final StyledText text;
	private final SdModel model;
	private final Var variable;
	private final ContentProposalAdapter adapter;

	/// Is true when the user explicitly asked for proposals. Only then we show
	/// proposals when there is no word at the cursor. Otherwise, the popup would
	/// also stay open after typing a space, for example.
	private boolean isExplicit;

	private EquationProposals(StyledText text, SdModel model, Var variable) {
		this.text = text;
		this.model = model;
		this.variable = variable;

		adapter = new ContentProposalAdapter(
			text,
			new TextAdapter(),
			this,
			KeyStroke.getInstance(SWT.CTRL, SWT.SPACE),
			activationChars());
		adapter.setAutoActivationDelay(200);
		adapter.setPopupSize(new Point(350, 200));

		// the popup is only opened at the cursor position with this style, and
		// below the text field otherwise. However, we insert the proposals on our
		// own, because they can replace a range in the text; see also the method
		// insertControlContents in the text adapter
		adapter.setProposalAcceptanceStyle(
			ContentProposalAdapter.PROPOSAL_INSERT);
		adapter.addContentProposalListener(this::insert);
		text.addVerifyKeyListener(this::onKey);
	}

	/// Adds the proposals to the given text. The given variable is the variable
	/// for which the equation is edited.
	static void on(StyledText text, SdModel model, Var variable) {
		new EquationProposals(text, model, variable);
	}

	/// The characters that open the popup when they are typed.
	private static char[] activationChars() {
		var chars = new StringBuilder("_$\"");
		// letters and digits of the Latin alphabets, including umlauts etc.
		for (char c = '0'; c < 'ɐ'; c++) {
			if (Character.isLetterOrDigit(c)) {
				chars.append(c);
			}
		}
		return chars.toString().toCharArray();
	}

	/// The styled text handles key events before the proposal adapter. Thus, we
	/// need to block the keys here that are handled in the popup. Otherwise,
	/// accepting a proposal with `Enter` would also add a line break.
	private void onKey(VerifyEvent e) {
		isExplicit = e.keyCode == SWT.SPACE && (e.stateMask & SWT.CTRL) != 0;
		if (isExplicit) {
			e.doit = false;
			return;
		}
		if (!adapter.isProposalPopupOpen())
			return;
		switch (e.keyCode) {
			case SWT.CR, SWT.KEYPAD_CR, SWT.LF, SWT.TAB, SWT.ESC,
					 SWT.ARROW_UP, SWT.ARROW_DOWN, SWT.PAGE_UP, SWT.PAGE_DOWN,
					 SWT.HOME, SWT.END -> e.doit = false;
			default -> {
			}
		}
	}

	@Override
	public IContentProposal[] getProposals(String contents, int position) {
		var proposals = EqnProposal.of(
			model, variable.name(), contents, position);
		if (!isExplicit && !proposals.isEmpty()) {
			var first = proposals.getFirst();
			if (first.start() == position)
				return new IContentProposal[0];
		}
		return proposals.stream()
			.map(p -> new Proposal(p, contents))
			.toArray(IContentProposal[]::new);
	}

	private void insert(IContentProposal proposal) {
		if (!(proposal instanceof Proposal(EqnProposal p, String eqn)))
			return;
		// the positions are only valid for the text of the proposal
		if (!eqn.equals(text.getText()))
			return;
		text.replaceTextRange(p.start(), p.end() - p.start(), p.text());
		text.setSelection(p.start() + p.cursor());
	}

	private record Proposal(
		EqnProposal proposal, String eqn
	) implements IContentProposal {

		@Override
		public String getContent() {
			return proposal.text();
		}

		@Override
		public int getCursorPosition() {
			return proposal.cursor();
		}

		@Override
		public String getLabel() {
			return proposal.label();
		}

		@Override
		public String getDescription() {
			return proposal.description();
		}
	}

	/// JFace only provides such adapters for simple text fields and combos.
	private static class TextAdapter implements IControlContentAdapter {

		@Override
		public void setControlContents(Control control, String s, int cursor) {
			if (control instanceof StyledText text) {
				text.setText(s);
				text.setSelection(cursor);
			}
		}

		@Override
		public void insertControlContents(Control control, String s, int cursor) {
			// nothing to do here: the proposal listener inserts the text
		}

		@Override
		public String getControlContents(Control control) {
			return control instanceof StyledText text ? text.getText() : "";
		}

		@Override
		public int getCursorPosition(Control control) {
			return control instanceof StyledText text ? text.getCaretOffset() : 0;
		}

		@Override
		public Rectangle getInsertionBounds(Control control) {
			if (!(control instanceof StyledText text))
				return new Rectangle(0, 0, 0, 0);
			int offset = text.getCaretOffset();
			var point = text.getLocationAtOffset(offset);
			return new Rectangle(
				point.x, point.y, 1, text.getLineHeight(offset));
		}

		@Override
		public void setCursorPosition(Control control, int index) {
			if (control instanceof StyledText text) {
				text.setSelection(index);
			}
		}
	}
}
