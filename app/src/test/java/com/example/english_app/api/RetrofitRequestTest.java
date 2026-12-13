package com.example.english_app.api;

import com.google.gson.Gson;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import okhttp3.Request;
import retrofit2.Call;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import static org.junit.Assert.*;

/** Build each request locally, without sending it or using real credentials. */
@RunWith(Parameterized.class)
public class RetrofitRequestTest {
    private static final Gson GSON = new Gson();
    private static final Retrofit CLIENT = new Retrofit.Builder()
            .baseUrl("https://example.invalid/api/v1/")
            .addConverterFactory(GsonConverterFactory.create(GSON)).build();

    @Parameterized.Parameters(name = "{0}")
    public static List<Object[]> routes() {
        List<Object[]> routes = new ArrayList<>();
        for (Class<?> api : new Class<?>[]{AuthApi.class, HomeApi.class, LearningApi.class,
                ProgressApi.class, ReviewApi.class, UserApi.class}) {
            for (Method method : api.getDeclaredMethods()) {
                if (method.getReturnType() == Call.class) {
                    routes.add(new Object[]{api.getSimpleName() + "." + method.getName(), method});
                }
            }
        }
        return routes;
    }

    private final Method method;

    public RetrofitRequestTest(String label, Method method) {
        this.method = method;
    }

    @Test public void buildsRequestUnderApiBase() throws Exception {
        Class<?>[] types = method.getParameterTypes();
        Object[] args = new Object[types.length];
        for (int i = 0; i < types.length; i++) {
            Class<?> type = types[i];
            if (type == String.class) args[i] = "sample";
            else if (type == Integer.class || type == int.class) args[i] = 1;
            else if (type == Boolean.class || type == boolean.class) args[i] = true;
            else args[i] = GSON.fromJson("{}", method.getGenericParameterTypes()[i]);
        }
        Object service = CLIENT.create(method.getDeclaringClass());
        Request request = ((Call<?>) method.invoke(service, args)).request();
        String path = request.url().encodedPath();
        assertEquals("example.invalid", request.url().host());
        assertTrue(path, path.startsWith("/api/v1/"));
        assertFalse(path, path.contains("//") || path.contains("%") || path.contains("{"));
    }
}
