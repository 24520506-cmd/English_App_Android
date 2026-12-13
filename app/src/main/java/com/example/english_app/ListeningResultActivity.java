package com.example.english_app;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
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
        findViewById(R.id.transcriptToggle).setOnClickListener(v -> toggleTranscript());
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
            JsonElement values = result.get("results");
            renderQuestionCards(values);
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

    private void renderQuestionCards(JsonElement values) {
        LinearLayout list = findViewById(R.id.explainList);
        list.removeAllViews();
        if (values == null || !values.isJsonArray()) return;
        JsonArray rows = values.getAsJsonArray();
        for (int i = 0; i < rows.size(); i++) {
            JsonElement value = rows.get(i);
            if (!value.isJsonObject()) continue;
            JsonObject row = value.getAsJsonObject();
            boolean correct = row.has("correct") && row.get("correct").getAsBoolean();

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            int padding = dp(14);
            card.setPadding(padding, padding, padding, padding);
            card.setBackgroundResource(R.drawable.lv_panel);
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
            if (list.getChildCount() > 0) cardParams.topMargin = dp(10);
            list.addView(card, cardParams);

            TextView heading = new TextView(this);
            heading.setText("CÂU " + (i + 1) + " · " + (correct ? "CHÍNH XÁC" : "CHƯA ĐÚNG"));
            heading.setTextColor(correct ? 0xff75e5c2 : 0xffffbd72);
            heading.setTextSize(13);
            heading.setTypeface(null, android.graphics.Typeface.BOLD);
            card.addView(heading);

            String prompt = questionPrompt(text(row, "question_id"));
            if (!prompt.isEmpty()) addResultText(card, prompt, 15, 0xfff4f6ff, true, dp(7));
            addResultText(card, "Bạn trả lời: " + valueOrFallback(text(row, "answer"), "—"),
                13, 0xffb8c4e1, false, dp(9));
            addResultText(card, "Đáp án: " + valueOrFallback(text(row, "correct_answer"), "Chưa có đáp án"),
                13, 0xfff4f6ff, true, dp(5));
            String explanation = text(row, "explanation");
            if (!explanation.isEmpty()) addResultText(card, explanation, 13, 0xffb8c4e1, false, dp(7));
        }
    }

    private void addResultText(LinearLayout parent, String value, int size, int color,
                               boolean bold, int topMargin) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextColor(color);
        text.setTextSize(size);
        if (bold) text.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = topMargin;
        parent.addView(text, params);
    }

    private String questionPrompt(String questionId) {
        String raw = getIntent().getStringExtra(LessonDetailActivity.EXTRA_LESSON_JSON);
        if (raw == null || questionId == null) return "";
        try {
            JsonObject lesson = JsonParser.parseString(raw).getAsJsonObject();
            JsonElement listeningValue = lesson.get("listening");
            if (listeningValue == null || !listeningValue.isJsonObject()) return "";
            JsonElement questionsValue = listeningValue.getAsJsonObject().get("questions");
            if (questionsValue == null || !questionsValue.isJsonArray()) return "";
            for (JsonElement value : questionsValue.getAsJsonArray()) {
                if (!value.isJsonObject()) continue;
                JsonObject question = value.getAsJsonObject();
                if (questionId.equals(text(question, "question_id"))) {
                    String prompt = text(question, "question");
                    return prompt.isEmpty() ? text(question, "sentence") : prompt;
                }
            }
        } catch (Exception ignored) { }
        return "";
    }

    private void toggleTranscript() {
        TextView transcript = findViewById(R.id.transcriptText);
        Button toggle = findViewById(R.id.transcriptToggle);
        boolean visible = transcript.getVisibility() == View.VISIBLE;
        transcript.setVisibility(visible ? View.GONE : View.VISIBLE);
        toggle.setText(visible ? "Xem transcript" : "Ẩn transcript");
    }

    private String valueOrFallback(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void startFlow(Class<?> target) {
        Intent intent = new Intent(this, target);
        for (String key : new String[] {LessonDetailActivity.EXTRA_CONTENT_ID,
                LessonDetailActivity.EXTRA_ATTEMPT_ID, LessonDetailActivity.EXTRA_LESSON_JSON,
                LessonDetailActivity.EXTRA_TOPIC_ID}) {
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
