package com.example.english_app;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public class ListeningResultActivity extends LearningBaseActivity {
    public static final String EXTRA_RESULT_JSON = "listening_submission_json";

    @Override protected int layout() { return R.layout.activity_listening_result; }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        renderServerResult();
        findViewById(R.id.next).setOnClickListener(v -> startFlow(WritingActivity.class));
        findViewById(R.id.repeat).setOnClickListener(v -> startFlow(ListeningActivity.class));
    }

    private void renderServerResult() {
        String raw = getIntent().getStringExtra(EXTRA_RESULT_JSON);
        if (raw == null) {
            ((TextView) findViewById(R.id.result)).setText("Chưa có kết quả từ máy chủ.");
            findViewById(R.id.explain).setVisibility(View.GONE);
            findViewById(R.id.transcript).setVisibility(View.GONE);
            return;
        }
        try {
            JsonObject result = JsonParser.parseString(raw).getAsJsonObject();
            int correct = result.has("correct") ? result.get("correct").getAsInt() : 0;
            int total = result.has("total") ? result.get("total").getAsInt() : 0;
            double accuracy = result.has("accuracy") ? result.get("accuracy").getAsDouble() : 0;
            ((TextView) findViewById(R.id.result)).setText(
                "Bạn trả lời đúng " + correct + "/" + total + " câu · Độ chính xác " + accuracy + "%");
            StringBuilder details = new StringBuilder();
            JsonElement values = result.get("results");
            if (values != null && values.isJsonArray()) {
                int index = 1;
                for (JsonElement value : values.getAsJsonArray()) {
                    if (!value.isJsonObject()) continue;
                    JsonObject row = value.getAsJsonObject();
                    if (details.length() > 0) details.append("\n\n");
                    details.append(index++).append(". ")
                        .append(row.has("correct") && row.get("correct").getAsBoolean() ? "Đúng" : "Chưa đúng")
                        .append(" · Đáp án: ").append(text(row, "correct_answer"));
                    String explanation = text(row, "explanation");
                    if (!explanation.isEmpty()) details.append("\n").append(explanation);
                }
            }
            ((TextView) findViewById(R.id.explainBody)).setText(details.length() == 0 ? "Không có phần giải thích." : details);
            String transcript = text(result, "transcript");
            if (transcript.isEmpty()) findViewById(R.id.transcript).setVisibility(View.GONE);
            else ((TextView) findViewById(R.id.transcriptText)).setText(transcript);
            boolean practice = result.has("is_practice") && result.get("is_practice").getAsBoolean();
            ((TextView) findViewById(R.id.eyebrow)).setText(practice ? "KẾT QUẢ LUYỆN TẬP" : "KẾT QUẢ BÀI NGHE");
        } catch (Exception invalid) {
            ((TextView) findViewById(R.id.result)).setText("Không đọc được kết quả từ máy chủ.");
            findViewById(R.id.explain).setVisibility(View.GONE);
            findViewById(R.id.transcript).setVisibility(View.GONE);
        }
    }

    private void startFlow(Class<?> target) {
        Intent intent = new Intent(this, target);
        for (String key : new String[] {LessonDetailActivity.EXTRA_CONTENT_ID,
                LessonDetailActivity.EXTRA_ATTEMPT_ID, LessonDetailActivity.EXTRA_LESSON_JSON,
                LearningProgress.EXTRA_TOPIC_ID}) {
            String value = getIntent().getStringExtra(key);
            if (value != null) intent.putExtra(key, value);
        }
        startActivity(intent);
    }

    private String text(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? "" : value.getAsString();
    }
}
