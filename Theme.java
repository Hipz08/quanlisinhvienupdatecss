import javafx.scene.Scene;
import javafx.scene.control.Dialog;

import java.net.URL;

// Gắn file style.css cho Scene và hộp thoại. Nếu không tìm thấy style.css thì
// chương trình vẫn chạy bình thường (chỉ mất phần làm đẹp).
public final class Theme{
    private static final String CSS_PATH = "/style.css";

    // Icon "mũ tốt nghiệp" (24x24) dùng chung cho logo và header
    public static final String CAP_ICON =
            "M5 13.18v4L12 21l7-3.82v-4L12 17l-7-3.82zM12 3L1 9l11 6 9-4.91V17h2V9L12 3z";

    private Theme(){}

    private static String cssUrl(){
        URL url = Theme.class.getResource(CSS_PATH);
        if (url == null)
            System.err.println("[Theme] Không tìm thấy " + CSS_PATH + " - hãy đặt style.css cùng thư mục với các file .java");
        return url == null ? null : url.toExternalForm();
    }

    public static void apply(Scene scene){
        String url = cssUrl();
        if (url != null && !scene.getStylesheets().contains(url))
            scene.getStylesheets().add(url);
    }

    public static void apply(Dialog<?> dialog){
        String url = cssUrl();
        if (url != null && !dialog.getDialogPane().getStylesheets().contains(url))
            dialog.getDialogPane().getStylesheets().add(url);
    }
}
