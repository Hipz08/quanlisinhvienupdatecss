import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.util.Comparator;
import java.util.function.Function;

public class TuitionApp extends Application{
    private enum Kind{ OK, ERROR, INFO }

    private final String username;      // null nếu chạy trực tiếp (không qua đăng nhập)
    private Stage stage;

    private final TuitionService service = new TuitionService();
    private final ObservableList<Student> data = FXCollections.observableArrayList();
    private final TableView<Student> table = new TableView<>();
    private FilteredList<Student> filtered;

    // Thanh tìm kiếm + thống kê
    private final TextField searchField = new TextField();
    private final Label countLabel = new Label();
    private final Label statTotal = new Label("–");
    private final Label statPaid = new Label("–");
    private final Label statUnpaid = new Label("–");
    private final Label statOutstanding = new Label("–");

    // Form
    private final TextField idField = new TextField();
    private final TextField nameField = new TextField();
    private final TextField majorField = new TextField();
    private final TextField creditField = new TextField();
    private final ComboBox<String> typeBox = new ComboBox<>();
    private final Label modeBadge = new Label();
    private final Label formHint = new Label();

    private final Button addBtn = new Button("Add student");
    private final Button updateBtn = new Button("Update");
    private final Button payBtn = new Button("Pay");
    private final Button invoiceBtn = new Button("Invoice + QR");
    private final Button deleteBtn = new Button("Delete");
    private final Button clearBtn = new Button("Clear");

    // Thanh trạng thái
    private final Label statusLabel = new Label();
    private final Region statusDot = new Region();
    private final PauseTransition statusTimer = new PauseTransition(Duration.seconds(4));

    public TuitionApp(){
        this(null);
    }

    public TuitionApp(String username){
        this.username = username;
    }

    public static void main(String[] args){
        launch(args);
    }

    @Override
    public void start(Stage stage){
        this.stage = stage;

        BorderPane root = new BorderPane();
        root.setTop(buildHeader());
        root.setCenter(buildCenter());
        root.setRight(buildForm());
        root.setBottom(buildStatusBar());

        Scene scene = new Scene(root, 1280, 720);
        Theme.apply(scene);
        scene.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE)
                clearForm();
        });

        stage.setTitle("Tuition management system");
        stage.setMinWidth(1100);
        stage.setMinHeight(660);
        stage.setScene(scene);
        stage.show();

        updateMode();
        try{
            refresh();
        } catch (RuntimeException e){
            // Mất kết nối database vẫn mở được cửa sổ, báo lỗi ở thanh trạng thái
            status("Could not load students: " + e.getMessage(), Kind.ERROR);
        }
    }

    // ===================== Xây dựng giao diện =====================

    private Node buildHeader(){
        SVGPath icon = new SVGPath();
        icon.setContent(Theme.CAP_ICON);
        icon.setScaleX(1.3);
        icon.setScaleY(1.3);
        icon.getStyleClass().add("header-icon");

        Label title = new Label("Tuition Management System");
        title.getStyleClass().add("app-title");
        Label subtitle = new Label("Students  ·  Invoices  ·  Payments");
        subtitle.getStyleClass().add("app-subtitle");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox header = new HBox(14, icon, new VBox(2, title, subtitle), spacer);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("app-header");

        if (username != null){
            Label user = new Label(username);
            user.getStyleClass().add("user-chip");
            Button signOut = new Button("Sign out");
            signOut.getStyleClass().add("btn-header");
            signOut.setOnAction(e -> signOut());
            header.getChildren().addAll(user, signOut);
        }
        return header;
    }

    private Node buildCenter(){
        HBox stats = new HBox(14,
                statCard("TOTAL STUDENTS", statTotal, "stat-blue"),
                statCard("PAID", statPaid, "stat-green"),
                statCard("UNPAID", statUnpaid, "stat-amber"),
                statCard("OUTSTANDING TUITION", statOutstanding, "stat-red"));

        filtered = new FilteredList<>(data, s -> true);
        searchField.setPromptText("Search by ID, name or major...");
        searchField.setPrefWidth(340);
        searchField.textProperty().addListener((obs, old, text) -> {
            String key = text == null ? "" : text.trim().toLowerCase();
            filtered.setPredicate(s -> key.isEmpty()
                    || s.getStudentId().toLowerCase().contains(key)
                    || s.getFullName().toLowerCase().contains(key)
                    || s.getMajor().toLowerCase().contains(key));
            updateCount();
        });
        countLabel.getStyleClass().add("muted");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox toolbar = new HBox(12, searchField, spacer, countLabel);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        configureTable();

        VBox tableCard = new VBox(12, toolbar, table);
        tableCard.getStyleClass().add("card");
        tableCard.setPadding(new Insets(16));
        VBox.setVgrow(table, Priority.ALWAYS);
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        VBox center = new VBox(14, stats, tableCard);
        center.setPadding(new Insets(18, 9, 18, 18));
        return center;
    }

    private VBox statCard(String title, Label value, String colorClass){
        Label t = new Label(title);
        t.getStyleClass().add("stat-title");
        value.getStyleClass().addAll("stat-value", colorClass);
        value.setMinWidth(Region.USE_PREF_SIZE);     // không bị cắt thành "..."
        VBox box = new VBox(4, t, value);
        box.getStyleClass().addAll("card", "stat-card");
        box.setPrefWidth(100);
        box.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
    }

    private void configureTable(){
        SortedList<Student> sorted = new SortedList<>(filtered);       // để bấm tiêu đề cột sắp xếp được
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setPlaceholder(new Label("No students found"));

        TableColumn<Student, String> credit = column("Credits", s -> String.valueOf(s.getCredit()), 95);
        credit.setStyle("-fx-alignment: CENTER;");
        credit.setComparator(Comparator.comparingInt(Integer::parseInt));   // sắp xếp theo số, không theo chữ

        TableColumn<Student, String> tuition = column("Tuition", s -> money(s.calculateTuition()), 140);
        tuition.setStyle("-fx-alignment: CENTER_RIGHT; -fx-font-weight: bold;");
        tuition.setComparator(Comparator.comparingLong(t -> Long.parseLong(t.replaceAll("\\D", ""))));

        table.getColumns().add(column("Student ID", Student::getStudentId, 105));
        table.getColumns().add(column("Name", Student::getFullName, 180));
        table.getColumns().add(column("Major", Student::getMajor, 170));
        table.getColumns().add(credit);
        table.getColumns().add(badgeColumn("Type", TuitionApp::typeOf,
                t -> "Policy".equals(t) ? "badge-policy" : "badge-regular", 100));
        table.getColumns().add(tuition);
        table.getColumns().add(badgeColumn("Status", s -> s.isPaid() ? "PAID" : "UNPAID",
                t -> "PAID".equals(t) ? "badge-paid" : "badge-unpaid", 110));

        table.getSelectionModel().selectedItemProperty().addListener((obs, old, s) -> {
            if (s != null){
                idField.setText(s.getStudentId());
                nameField.setText(s.getFullName());
                majorField.setText(s.getMajor());
                creditField.setText(String.valueOf(s.getCredit()));
                typeBox.setValue(typeOf(s));
            } else{
                clearFields();
            }
            updateMode();
        });
    }

    private Node buildForm(){
        Label heading = new Label("Student details");
        heading.getStyleClass().add("card-title");
        heading.setMinWidth(Region.USE_PREF_SIZE);
        modeBadge.getStyleClass().add("badge");
        modeBadge.setMinWidth(Region.USE_PREF_SIZE);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox top = new HBox(8, heading, spacer, modeBadge);
        top.setAlignment(Pos.CENTER_LEFT);

        idField.setPromptText("e.g. SV001");
        nameField.setPromptText("e.g. Nguyen Van A");
        majorField.setPromptText("e.g. Information Technology");
        creditField.setPromptText("e.g. 15");
        creditField.setTextFormatter(new TextFormatter<String>(
                c -> c.getControlNewText().matches("\\d{0,6}") ? c : null));    // chỉ cho nhập số
        typeBox.getItems().addAll("Regular", "Policy");
        typeBox.setValue("Regular");
        typeBox.setMaxWidth(Double.MAX_VALUE);

        // Nhấn Enter trong ô nhập = Add (khi thêm mới) hoặc Update (khi đang sửa)
        for (TextField f : new TextField[]{idField, nameField, majorField, creditField})
            f.setOnAction(e -> run(this::submit));

        formHint.getStyleClass().add("hint");
        formHint.setWrapText(true);
        formHint.setMinHeight(Region.USE_PREF_SIZE);

        addBtn.getStyleClass().add("btn-primary");
        updateBtn.getStyleClass().add("btn-outline");
        payBtn.getStyleClass().add("btn-success");
        invoiceBtn.getStyleClass().add("btn-outline");
        deleteBtn.getStyleClass().add("btn-danger");
        clearBtn.getStyleClass().add("btn-ghost");

        addBtn.setOnAction(e -> run(this::addStudent));
        updateBtn.setOnAction(e -> run(this::updateStudent));
        deleteBtn.setOnAction(e -> run(this::deleteStudent));
        payBtn.setOnAction(e -> run(this::pay));
        invoiceBtn.setOnAction(e -> run(this::showInvoice));
        clearBtn.setOnAction(e -> clearForm());

        GridPane buttons = new GridPane();
        buttons.setHgap(10);
        buttons.setVgap(10);
        buttons.getColumnConstraints().addAll(halfColumn(), halfColumn());
        buttons.add(addBtn, 0, 0);
        buttons.add(updateBtn, 1, 0);
        buttons.add(payBtn, 0, 1);
        buttons.add(invoiceBtn, 1, 1);
        buttons.add(deleteBtn, 0, 2);
        buttons.add(clearBtn, 1, 2);
        for (Node n : buttons.getChildren())
            ((Button) n).setMaxWidth(Double.MAX_VALUE);

        VBox creditBox = field("Credits", creditField);
        VBox typeBoxField = field("Student type", typeBox);
        for (VBox b : new VBox[]{creditBox, typeBoxField}){
            b.setPrefWidth(100);
            HBox.setHgrow(b, Priority.ALWAYS);
        }
        HBox creditAndType = new HBox(10, creditBox, typeBoxField);

        VBox card = new VBox(12, top,
                field("Student ID", idField),
                field("Full name", nameField),
                field("Major", majorField),
                creditAndType,
                formHint,
                buttons);
        card.getStyleClass().add("card");
        card.setPadding(new Insets(18, 20, 20, 20));
        card.setPrefWidth(330);
        card.setMinWidth(330);

        VBox wrap = new VBox(card);
        wrap.setPadding(new Insets(18, 18, 18, 9));
        return wrap;
    }

    private static ColumnConstraints halfColumn(){
        ColumnConstraints cc = new ColumnConstraints();
        cc.setPercentWidth(50);
        return cc;
    }

    private VBox field(String label, Node input){
        Label l = new Label(label);
        l.getStyleClass().add("field-label");
        return new VBox(5, l, input);
    }

    private Node buildStatusBar(){
        statusDot.getStyleClass().add("status-dot");
        HBox bar = new HBox(statusDot, statusLabel);
        bar.getStyleClass().add("status-bar");
        statusTimer.setOnFinished(e -> status("Ready", Kind.INFO));
        status("Ready", Kind.INFO);
        return bar;
    }

    // ===================== Trạng thái giao diện =====================

    // Chế độ "thêm mới" (chưa chọn dòng nào) hoặc "đang sửa" (đã chọn 1 sinh viên)
    private void updateMode(){
        Student s = table.getSelectionModel().getSelectedItem();
        boolean editing = s != null;

        idField.setDisable(editing);       // mã sinh viên và loại sinh viên không đổi được
        typeBox.setDisable(editing);
        addBtn.setDisable(editing);
        updateBtn.setDisable(!editing);
        deleteBtn.setDisable(!editing);
        invoiceBtn.setDisable(!editing);
        payBtn.setDisable(!editing || s.isPaid());

        modeBadge.getStyleClass().removeAll("badge-new", "badge-edit");
        modeBadge.getStyleClass().add(editing ? "badge-edit" : "badge-new");
        modeBadge.setText(editing ? "EDITING" : "NEW");
        formHint.setText(editing
                ? (s.isPaid() ? "Already paid. ID and type are locked." : "ID and type are locked. Esc = new student.")
                : "Select a row in the table to edit it.");
    }

    private void updateStats(){
        int total = data.size();
        long paid = data.stream().filter(Student::isPaid).count();
        double outstanding = data.stream().filter(s -> !s.isPaid()).mapToDouble(Student::calculateTuition).sum();
        statTotal.setText(String.valueOf(total));
        statPaid.setText(String.valueOf(paid));
        statUnpaid.setText(String.valueOf(total - paid));
        statOutstanding.setText(money(outstanding));
    }

    private void updateCount(){
        countLabel.setText("Showing " + filtered.size() + " of " + data.size() + " students");
    }

    private void status(String message, Kind kind){
        String name = kind.name().toLowerCase();
        statusLabel.setText(message);
        statusLabel.getStyleClass().removeAll("status-ok", "status-error", "status-info");
        statusLabel.getStyleClass().add("status-" + name);
        statusDot.getStyleClass().removeAll("status-dot-ok", "status-dot-error", "status-dot-info");
        statusDot.getStyleClass().add("status-dot-" + name);
        statusTimer.stop();
        if (kind == Kind.OK)
            statusTimer.playFromStart();     // thông báo thành công tự mất sau 4 giây
    }

    // ===================== Hành động =====================

    private void submit(){
        if (table.getSelectionModel().getSelectedItem() == null)
            addStudent();
        else
            updateStudent();
    }

    private void addStudent(){
        String id = idField.getText().trim();
        Student s = "Policy".equals(typeBox.getValue())
                ? new PolicyStudent(id, nameField.getText(), majorField.getText(), readCredit())
                : new RegularStudent(id, nameField.getText(), majorField.getText(), readCredit());
        service.addStudent(s);
        refresh();
        clearForm();
        status("Student " + id + " added.", Kind.OK);
    }

    private void updateStudent(){
        String id = idField.getText().trim();
        service.updateStudent(id, nameField.getText(), majorField.getText(), readCredit());
        refresh();
        status("Student " + id + " updated.", Kind.OK);
    }

    private void deleteStudent(){
        Student s = service.getStudentById(idField.getText().trim());
        if (confirm("Delete student", "Delete " + s.getFullName() + " (" + s.getStudentId() + ")?\nThis cannot be undone.", "Delete", "btn-danger")){
            service.deleteStudent(s.getStudentId());
            refresh();
            clearForm();
            status("Student " + s.getStudentId() + " deleted.", Kind.OK);
        }
    }

    private void pay(){
        Student s = service.getStudentById(idField.getText().trim());
        if (confirm("Confirm payment", "Mark tuition of " + s.getFullName() + " (" + money(s.calculateTuition()) + ") as paid?", "Pay", "btn-success")){
            service.payTuition(s.getStudentId());
            refresh();
            status("Tuition of " + s.getStudentId() + " marked as paid.", Kind.OK);
        }
    }

    private void showInvoice(){
        TuitionInvoice inv = service.createInvoice(idField.getText().trim());

        Label title = new Label("TUITION INVOICE");
        title.getStyleClass().add("invoice-title");
        Label badge = new Label(inv.isPaid() ? "PAID" : "UNPAID");
        badge.getStyleClass().addAll("badge", inv.isPaid() ? "badge-paid" : "badge-unpaid");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox top = new HBox(10, title, spacer, badge);
        top.setAlignment(Pos.CENTER_LEFT);

        GridPane info = new GridPane();
        info.setHgap(20);
        info.setVgap(8);
        addInfoRow(info, 0, "Student ID", inv.getStudentId());
        addInfoRow(info, 1, "Name", inv.getFullName());
        addInfoRow(info, 2, "Major", inv.getMajor());
        addInfoRow(info, 3, "Credits", String.valueOf(inv.getCredit()));

        Region sep = new Region();
        sep.getStyleClass().add("invoice-sep");

        Label totalText = new Label("Total tuition");
        totalText.getStyleClass().add("kv-key");
        Label total = new Label(money(inv.getTotalPrice()));
        total.getStyleClass().add("invoice-total");
        Region spacer2 = new Region();
        HBox.setHgrow(spacer2, Priority.ALWAYS);
        HBox totalRow = new HBox(10, totalText, spacer2, total);
        totalRow.setAlignment(Pos.CENTER_LEFT);

        Label qrCaption = new Label(inv.getQrContent());
        qrCaption.getStyleClass().addAll("muted", "mono");
        VBox qrBox = new VBox(8, new ImageView(makeQr(inv.getQrContent(), 200)), qrCaption);
        qrBox.getStyleClass().add("qr-box");
        qrBox.setAlignment(Pos.CENTER);
        VBox qrWrap = new VBox(qrBox);
        qrWrap.setAlignment(Pos.CENTER);

        VBox box = new VBox(14, top, info, sep, totalRow, qrWrap);
        box.setPadding(new Insets(20, 22, 14, 22));
        box.setPrefWidth(380);

        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Invoice");
        dialog.initOwner(stage);
        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.getDialogPane().lookupButton(ButtonType.CLOSE).getStyleClass().add("btn-primary");
        Theme.apply(dialog);
        dialog.showAndWait();
    }

    private void addInfoRow(GridPane grid, int row, String key, String value){
        Label k = new Label(key);
        k.getStyleClass().add("kv-key");
        Label v = new Label(value);
        v.getStyleClass().add("kv-val");
        grid.addRow(row, k, v);
    }

    private void signOut(){
        new LoginApp().start(new Stage());
        stage.close();
    }

    // ===================== Hỗ trợ =====================

    private int readCredit(){
        try{
            return Integer.parseInt(creditField.getText().trim());
        } catch (NumberFormatException e){
            throw new TuitionException("Credits must be a number!");
        }
    }

    // Tải lại danh sách từ database, giữ nguyên dòng đang chọn (nếu còn tồn tại)
    private void refresh(){
        String keep = table.getSelectionModel().getSelectedItem() == null
                ? null : table.getSelectionModel().getSelectedItem().getStudentId();
        data.setAll(service.getAllStudents());
        updateStats();
        updateCount();
        if (keep != null){
            for (Student s : filtered){
                if (s.getStudentId().equals(keep)){
                    table.getSelectionModel().select(s);
                    break;
                }
            }
        }
    }

    private void clearForm(){
        table.getSelectionModel().clearSelection();
        clearFields();
        updateMode();
    }

    private void clearFields(){
        idField.clear();
        nameField.clear();
        majorField.clear();
        creditField.clear();
        typeBox.setValue("Regular");
    }

    private void run(Runnable action){
        try{
            action.run();
        } catch (RuntimeException e){
            Alert a = new Alert(Alert.AlertType.ERROR, e.getMessage());
            a.setTitle("Error");
            a.setHeaderText(null);
            a.initOwner(stage);
            Theme.apply(a);
            a.showAndWait();
        }
    }

    private boolean confirm(String title, String message, String okText, String okStyle){
        ButtonType ok = new ButtonType(okText, ButtonBar.ButtonData.OK_DONE);
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, message, ok, ButtonType.CANCEL);
        a.setTitle(title);
        a.setHeaderText(null);
        a.setGraphic(null);
        a.initOwner(stage);
        a.getDialogPane().lookupButton(ok).getStyleClass().add(okStyle);
        Theme.apply(a);
        return a.showAndWait().orElse(ButtonType.CANCEL) == ok;
    }

    private static String money(double amount){
        return String.format("%,.0f ₫", amount);
    }

    private static String typeOf(Student s){
        return s instanceof PolicyStudent ? "Policy" : "Regular";
    }

    private static TableColumn<Student, String> column(String title, Function<Student, String> getter, double width){
        TableColumn<Student, String> col = new TableColumn<>(title);
        col.setCellValueFactory(cell -> new SimpleStringProperty(getter.apply(cell.getValue())));
        col.setPrefWidth(width);
        col.setMinWidth(width * 0.8);
        return col;
    }

    // Cột hiển thị giá trị dạng "nhãn màu" (badge)
    private static TableColumn<Student, String> badgeColumn(String title, Function<Student, String> getter,
                                                            Function<String, String> styleFor, double width){
        TableColumn<Student, String> col = column(title, getter, width);
        col.setCellFactory(c -> new TableCell<Student, String>(){
            @Override
            protected void updateItem(String item, boolean empty){
                super.updateItem(item, empty);
                if (empty || item == null){
                    setGraphic(null);
                } else{
                    Label badge = new Label(item);
                    badge.getStyleClass().addAll("badge", styleFor.apply(item));
                    setGraphic(badge);
                }
                setText(null);
            }
        });
        return col;
    }

    private static WritableImage makeQr(String content, int size){
        try{
            BitMatrix matrix = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size);
            WritableImage img = new WritableImage(size, size);
            PixelWriter pw = img.getPixelWriter();
            for (int x = 0; x < size; x++)
                for (int y = 0; y < size; y++)
                    pw.setColor(x, y, matrix.get(x, y) ? Color.BLACK : Color.WHITE);
            return img;
        } catch (WriterException e){
            throw new TuitionException("Can't create QR code!");
        }
    }
}
