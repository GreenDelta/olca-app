package org.openlca.app.editors.sd.editor.graph.actions.vardialog;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.StyleRange;
import org.eclipse.swt.custom.StyledText;
import org.openlca.app.util.Colors;
import org.openlca.sd.eqn.EqnError;
import org.openlca.sd.eqn.EqnSyntax;
import org.openlca.sd.eqn.EqnToken;
import org.openlca.sd.eqn.EvalContext;
import org.openlca.sd.model.Id;
import org.openlca.sd.model.SdModel;
import org.openlca.sd.model.Var;

/// Adds syntax highlighting to a text field with an equation. Syntax errors and
/// unknown names are underlined. They are also shown in the tooltip of the text.
/// This is only a hint for the user, it does not block anything.
final class EquationStyler {

	/// Errors are not shown immediately as an equation is most of the time
	/// incomplete while typing.
	private static final int CHECK_DELAY = 500;

	private final StyledText text;
	private final SdModel model;
	private final Set<Id> functions = new EvalContext().funcNames();
	private final Runnable check = this::check;

	private EquationStyler(StyledText text, SdModel model) {
		this.text = text;
		this.model = model;
	}

	/// Adds the syntax highlighting to the given text. The variables of the model
	/// are used to check the names in the equation.
	static void on(StyledText text, SdModel model) {
		var styler = new EquationStyler(text, model);
		text.addModifyListener(_ -> styler.update());
		styler.update();
	}

	private void update() {
		applyStyles(List.of());
		// this replaces a check that is already scheduled
		text.getDisplay().timerExec(CHECK_DELAY, check);
	}

	private void check() {
		if (text.isDisposed())
			return;
		var errors = errorsOf(text.getText());
		applyStyles(errors);
	}

	private List<EqnError> errorsOf(String eqn) {
		var errors = new ArrayList<EqnError>();
		EqnSyntax.errorOf(eqn).ifPresent(errors::add);
		var variables = model.vars().stream()
			.map(Var::name)
			.collect(Collectors.toSet());
		for (var token : EqnSyntax.tokensOf(eqn)) {
			if (token.type() == EqnToken.Type.VARIABLE
				&& !variables.contains(token.id())) {
				errors.add(new EqnError(token.start(), token.end(),
					"unknown variable: " + token.text()));
			}
			if (token.type() == EqnToken.Type.FUNCTION
				&& !functions.contains(token.id())) {
				errors.add(new EqnError(token.start(), token.end(),
					"unknown function: " + token.text()));
			}
		}
		return errors;
	}

	private void applyStyles(List<EqnError> errors) {
		var eqn = text.getText();

		// style ranges must not overlap, but errors can be at any position. So we
		// first collect the style of each character and then group them
		var types = new EqnToken.Type[eqn.length()];
		for (var token : EqnSyntax.tokensOf(eqn)) {
			for (int i = token.start(); i < token.end(); i++) {
				types[i] = token.type();
			}
		}
		var isError = new boolean[eqn.length()];
		for (var error : errors) {
			for (int i = error.start(); i < error.end(); i++) {
				isError[i] = true;
			}
		}

		var ranges = new ArrayList<StyleRange>();
		int start = 0;
		for (int i = 1; i <= eqn.length(); i++) {
			if (i < eqn.length()
				&& types[i] == types[start]
				&& isError[i] == isError[start]) {
				continue;
			}
			ranges.add(rangeOf(start, i - start, types[start], isError[start]));
			start = i;
		}
		text.setStyleRanges(ranges.toArray(StyleRange[]::new));

		var messages = errors.stream()
			.map(EqnError::message)
			.distinct()
			.collect(Collectors.joining("\n"));
		text.setToolTipText(messages.isEmpty() ? null : messages);
	}

	private StyleRange rangeOf(
		int start, int length, EqnToken.Type type, boolean isError
	) {
		var range = new StyleRange();
		range.start = start;
		range.length = length;

		boolean dark = isDark();
		switch (type) {
			case KEYWORD -> {
				range.foreground = Colors.fromHex(dark ? "#cf8e6d" : "#0033b3");
				range.fontStyle = SWT.BOLD;
			}
			case FUNCTION ->
				range.foreground = Colors.fromHex(dark ? "#56a8f5" : "#00627a");
			case CONSTANT ->
				range.foreground = Colors.fromHex(dark ? "#c77dbb" : "#871094");
			case NUMBER ->
				range.foreground = Colors.fromHex(dark ? "#2aacb8" : "#1750eb");
			case COMMENT -> {
				range.foreground = Colors.fromHex(dark ? "#9a9da3" : "#707070");
				range.fontStyle = SWT.ITALIC;
			}
			case VARIABLE, SUBSCRIPT, SYMBOL -> {
			}
			case null -> {
			}
		}

		if (isError) {
			range.underline = true;
			range.underlineStyle = SWT.UNDERLINE_ERROR;
			range.underlineColor = Colors.fromHex(dark ? "#ff6b68" : "#d32f2f");
		}
		return range;
	}

	/// We check the real background here, as it depends on the theme and the
	/// state of the text field.
	private boolean isDark() {
		var rgb = text.getBackground().getRGB();
		return 0.299 * rgb.red + 0.587 * rgb.green + 0.114 * rgb.blue < 128;
	}
}
