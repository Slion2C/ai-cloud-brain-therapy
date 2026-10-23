import java.net.HttpURLConnection;
import java.net.URI;

/** No credentials or patient data: tests DNS/TLS/HTTP reachability from the service container. */
public class ExamNetworkProbe {
    public static void main(String[] args) throws Exception {
        for (int i = 1; i <= 3; i++) {
            long start = System.nanoTime();
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) URI.create("https://api.siliconflow.cn/v1/models").toURL().openConnection();
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(15000);
                System.out.println("attempt=" + i + " http=" + connection.getResponseCode()
                        + " elapsedMs=" + (System.nanoTime() - start) / 1_000_000);
            } catch (Exception e) {
                Throwable cause = e;
                while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
                System.out.println("attempt=" + i + " error=" + e.getClass().getSimpleName()
                        + " root=" + cause.getClass().getSimpleName()
                        + " elapsedMs=" + (System.nanoTime() - start) / 1_000_000);
            } finally {
                if (connection != null) connection.disconnect();
            }
        }
    }
}
