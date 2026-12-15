package org.openlca.app.editors.sd.editor.graph.edit;

import org.eclipse.draw2d.Graphics;
import org.eclipse.draw2d.IFigure;
import org.eclipse.draw2d.PolylineConnection;
import org.eclipse.draw2d.PolylineDecoration;
import org.eclipse.gef.editparts.AbstractConnectionEditPart;
import org.eclipse.swt.SWT;
import org.openlca.app.components.graphics.themes.Theme;
import org.openlca.app.components.graphics.themes.Theme.Box;
import org.openlca.app.editors.sd.editor.graph.model.LinkType;
import org.openlca.app.editors.sd.editor.graph.model.VarLink;
import org.openlca.sd.model.Auxil;
import org.openlca.sd.model.Rate;
import org.openlca.sd.model.Stock;

class LinkPart extends AbstractConnectionEditPart {

	private final Theme theme;

	LinkPart(VarLink model, Theme theme) {
		setModel(model);
		this.theme = theme;
	}

	@Override
	protected IFigure createFigure() {
		var connection = new PolylineConnection() {
			@Override
			public void paint(Graphics g) {
				g.setAntialias(SWT.ON);
				super.paint(g);
			}
		};
		connection.setTargetDecoration(new PolylineDecoration());
		return connection;
	}

	@Override
	protected void createEditPolicies() {
	}

	@Override
	public VarLink getModel() {
		return super.getModel() instanceof VarLink link ? link : null;
	}

	@Override
	protected void refreshVisuals() {
		if (!(getFigure() instanceof PolylineConnection con)) {
			return;
		}
		var link = getModel();
		if (link == null || link.source() == null) {
			return;
		}

		// we just re-use the colors from the theme here, the box types have no
		// specific meaning. Links between stocks and flows always have the color
		// of the flow; other links have the color of the variable that is used.
		boolean isStockFlow = link.type() == LinkType.STOCK_IO;
		var box = isStockFlow
			? Box.SUB_SYSTEM
			: switch (link.source().variable()) {
				case Auxil ignore -> Box.RESULT;
				case Stock ignore -> Box.DEFAULT;
				case Rate ignore -> Box.SUB_SYSTEM;
		};
		con.setForegroundColor(theme.boxBorderColor(box));
		con.setLineWidth(isStockFlow ? 2 : 1);
	}

}
