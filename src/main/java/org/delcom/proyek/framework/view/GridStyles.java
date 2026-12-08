package org.delcom.proyek.framework.view;

import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;

/**
 * Applies consistent table styling to Vaadin {@link Grid} instances.
 */
public final class GridStyles {

    private GridStyles() {
    }

    /**
     * Applies full-width responsive row striping and borderless Aura styling to a grid.
     *
     * @param grid target grid
     * @param <T>  row item type
     */
    public static <T> void apply(Grid<T> grid) {
        grid.addClassName("cashflow-grid");
        grid.addThemeVariants(GridVariant.ROW_STRIPES, GridVariant.NO_BORDER);
        grid.setWidthFull();
    }
}
