package com.example.english_app;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import com.example.english_app.api.AuthRepository;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public class LessonCompleteActivity extends LearningBaseActivity {
    public static final String EXTRA_RESULT_JSON = "writing_submission_json";

    @Override protected int layout() { return R.layout.activity_lesson_complete; }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ((TextView) findViewById(R.id.title)).setText("Hoàn thành bài học");
        findViewById(R.id.feedback).setVisibility(View.GONE);
        findViewById(R.id.feedback).setOnClickListener(v -> openFeedback());
        findViewById(R.id.finishStepTwo).setOnClickListener(v -> returnHome());
        String raw = getIntent().getStringExtra(EXTRA_RESULT_JSON);
        if (raw != null) showSubmission(raw);
        else loadCompletedAttempt();
    }

    private void loadCompletedAttempt() {
        String contentId = getIntent().getStringExtra(LessonDetailActivity.EXTRA_CONTENT_ID);
        String attemptId = getIntent().getStringExtra(LessonDetailActivity.EXTRA_ATTEMPT_ID);
        if (contentId == null || attemptId == null) {
            ((TextView) findViewById(R.id.doneDesc)).setText("Chưa nhận được xác nhận hoàn thành từ máy chủ.");
            return;
        }
        AuthRepository.get(this).learningAttempt(contentId, attemptId,
            new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject response) {
                    if (isFinishing()) return;
                    JsonElement value = response.get("writing_submission");
                    if (value != null && value.isJsonObject()) showSubmission(value.getAsJsonObject().toString());
                    else ((TextView) findViewById(R.id.doneDesc)).setText("Lượt học đã được máy chủ xác nhận hoàn thành.");
                }
                @Override public void failure(String code, String message) {
                    ((TextView) findViewById(R.id.doneDesc)).setText(message);
                }
            });
    }

    private void showSubmission(String raw) {
        try {
            JsonObject response = JsonParser.parseString(raw).getAsJsonObject();
            boolean completed = response.has("completed") && response.get("completed").getAsBoolean();
            ((TextView) findViewById(R.id.done)).setText(completed ? "ĐÃ LƯU BÀI VIẾT" : "ĐANG CHỜ XÁC NHẬN");
            String status = text(response, "feedback_status");
            ((TextView) findViewById(R.id.doneDesc)).setText("Bài viết đã được máy chủ lưu thành công."
                + ("not_configured".equals(status) ? " Nhận xét AI hiện chưa được cấu hình." : ""));
            JsonElement answers = response.get("answers");
            StringBuilder summary = new StringBuilder();
            if (answers != null && answers.isJsonArray()) {
                for (JsonElement item : answers.getAsJsonArray()) {
                    if (!item.isJsonObject()) continue;
                    JsonObject answer = item.getAsJsonObject();
                    if (summary.length() > 0) summary.append("\n\n");
                    summary.append(text(answer, "text"));
                    JsonElement missing = answer.get("missing_target");
                    if (missing != null && missing.isJsonArray() && !missing.getAsJsonArray().isEmpty())
                        summary.append("\nTừ mục tiêu cần bổ sung: ").append(missing.getAsJsonArray().get(0).getAsString());
                }
            }
            if (summary.length() > 0) ((TextView) findViewById(R.id.summaryBody)).setText(summary);
            JsonObject points = response.has("points") && response.get("points").isJsonObject()
                ? response.getAsJsonObject("points") : new JsonObject();
            ((TextView) findViewById(R.id.pointsTitle)).setText("Điểm học tập");
            ((TextView) findViewById(R.id.pointsBody)).setText("Được cộng " + text(points, "awarded_points")
                + " điểm" + ("0".equals(text(points, "capped_points")) ? "" : " · Đã chạm trần điểm trong ngày"));
            if ("not_configured".equals(status))
                ((TextView) findViewById(R.id.doneDesc)).setText("Bài viết đã được lưu. Dịch vụ nhận xét AI chưa được cấu hình.");
            String attemptId = getIntent().getStringExtra(LessonDetailActivity.EXTRA_ATTEMPT_ID);
            if (completed && attemptId != null) findViewById(R.id.feedback).setVisibility(View.VISIBLE);
        } catch (Exception ignored) {
            ((TextView) findViewById(R.id.doneDesc)).setText("Bài viết đã được máy chủ xác nhận.");
        }
    }

    private String text(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? "" : value.getAsString();
    }

    private void returnHome() {
        Intent home = new Intent(this, HomeActivity.class);
        home.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(home); finish();
    }

    private void openFeedback() {
        String attemptId = getIntent().getStringExtra(LessonDetailActivity.EXTRA_ATTEMPT_ID);
        if (attemptId == null) return;
        Intent intent = new Intent(this, WritingFeedbackActivity.class);
        intent.putExtra(LessonDetailActivity.EXTRA_ATTEMPT_ID, attemptId);
        intent.putExtra(LessonDetailActivity.EXTRA_CONTENT_ID,
            getIntent().getStringExtra(LessonDetailActivity.EXTRA_CONTENT_ID));
        startActivity(intent);
    }
}
