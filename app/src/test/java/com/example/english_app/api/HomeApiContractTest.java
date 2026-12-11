package com.example.english_app.api;

import org.junit.Test;
import retrofit2.http.GET;
import retrofit2.http.Path;
import retrofit2.http.Query;

import static org.junit.Assert.assertEquals;

public class HomeApiContractTest {
    @Test
    public void lessonAudioAssetRouteMatchesBackendPathVariables() throws Exception {
        java.lang.reflect.Method method = HomeApi.class.getMethod("lessonAudioAsset", String.class,
                String.class, String.class, String.class);
        GET route = method.getAnnotation(GET.class);
        Path contentId = method.getParameters()[1].getAnnotation(Path.class);
        Path assetId = method.getParameters()[2].getAnnotation(Path.class);
        Query attemptId = method.getParameters()[3].getAnnotation(Query.class);

        assertEquals("lessons/{content_id}/audio-assets/{asset_id}", route.value());
        assertEquals("content_id", contentId.value());
        assertEquals("asset_id", assetId.value());
        assertEquals("attempt_id", attemptId.value());
    }
}
