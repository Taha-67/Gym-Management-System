package in.ironline.ui;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Skin;
import javafx.scene.control.TableColumnBase;
import javafx.scene.control.TableView;
import javafx.scene.control.skin.NestedTableColumnHeader;
import javafx.scene.control.skin.TableColumnHeader;
import javafx.scene.control.skin.TableHeaderRow;
import javafx.scene.control.skin.TableViewSkin;

final class CenteredRecordTable<T> extends TableView<T> {
    @Override protected Skin<?> createDefaultSkin() {
        return new TableViewSkin<>(this) {
            @Override protected TableHeaderRow createTableHeaderRow() {
                return new TableHeaderRow(this) {
                    @Override protected NestedTableColumnHeader createRootHeader() {
                        return new NestedTableColumnHeader(null) {
                            @Override protected TableColumnHeader createTableColumnHeader(TableColumnBase column) {
                                return column != null && column.getColumns().isEmpty() ? new CenteredHeader(column)
                                        : super.createTableColumnHeader(column);
                            }
                        };
                    }
                };
            }
        };
    }

    private static final class CenteredHeader extends TableColumnHeader {
        CenteredHeader(TableColumnBase<?, ?> column) {
            super(column);
        }

        @Override protected void layoutChildren() {
            super.layoutChildren();
            // The default skin owns the sort indicator, including multi-column sort order.
            if (getChildren().size() != 2 || !(getChildren().getFirst() instanceof Label heading)) return;
            Node indicator = getChildren().getLast();
            if (!indicator.isVisible()) return;
            double gap = snapSpaceX(5);
            double width = Math.max(0, Math.min(heading.prefWidth(-1), heading.getWidth() - gap));
            double indicatorWidth = indicator.getLayoutBounds().getWidth();
            double left = snapPositionX((getWidth() - width - gap - indicatorWidth) / 2);
            heading.resizeRelocate(left, heading.getLayoutY(), width, heading.getHeight());
            indicator.relocate(left + width + gap, indicator.getLayoutY());
        }
    }
}
