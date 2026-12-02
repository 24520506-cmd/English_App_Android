package com.example.english_app;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import com.example.english_app.api.AuthRepository;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

public class WritingRevisionActivity extends LearningBaseActivity {
    private String attemptId;
    private String promptId;
    private EditText revision;
    private TextView message;
    private View send;

    @Override protected int layout() { return R.layout.activity_writing_revision; }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        attemptId = getIntent().getStringExtra(LessonDetailActivity.EXTRA_ATTEMPT_ID);
        promptId = getIntent().getStringExtra("writing_prompt_id");
        revision = findViewById(R.id.revision);
        message = findViewById(R.id.error);
        send = findViewById(R.id.send);
        ((TextView) findViewById(R.id.oldBody)).setText(
            getIntent().getStringExtra("writing_original") == null
                ? "Không có bản gốc được truyền vào." : getIntent().getStringExtra("writing_original"));
        findViewById(R.id.finishStepTwo).setOnClickListener(v -> returnToFeedback());
        if (attemptId == null || promptId == null) {
            message.setText("Thiếu thông tin câu viết. Hãy mở từ trang nhận xét bài học.");
            send.setEnabled(false);
        }
        send.setOnClickListener(v -> submitCorrection());
    }

    private void submitCorrection() {
        String value = revision.getText().toString().trim();
        if (value.split("\\s+").length < 3) {
            message.setText("Câu sửa cần ít nhất ba từ tiếng Anh."); return;
        }
        send.setEnabled(false); message.setText("Đang gửi câu sửa…");
        AuthRepository.get(this).submitWritingCorrection(attemptId, promptId, value,
            new AuthRepository.Result<JsonObject>() {
                @Override public void success(JsonObject response) {
                    if (isFinishing()) return;
                    message.setText("Đã gửi câu sửa. Nhận xét mới đang được xử lý.");
                    revision.setEnabled(false);
                    ((TextView) send).setText("Đã gửi câu sửa");
                }
                @Override public void failure(String code, String error) {
                    if (isFinishing()) return;
                    // A timeout may happen after the backend stored version two. Check before
                    // telling the learner the correction failed or allowing another attempt.
                    AuthRepository.get(WritingRevisionActivity.this).writingFeedback(attemptId,
                        new AuthRepository.Result<JsonObject>() {
                            @Override public void success(JsonObject result) {
                                if (hasCorrection(result, promptId)) {
                                    message.setText("Câu sửa đã được máy chủ lưu và đang nhận xét.");
                                    revision.setEnabled(false);
                                    ((TextView) send).setText("Đã gửi câu sửa");
                                } else {
                                    message.setText(error == null ? "Không gửi được câu sửa." : error);
                                    send.setEnabled(true);
                                }
                            }
                            @Override public void failure(String checkCode, String checkMessage) {
                                message.setText(error == null ? "Không xác nhận được trạng thái câu sửa. Thử tải nhận xét lại." : error);
                                send.setEnabled(true);
                            }
                        });
                }
            });
    }

    private boolean hasCorrection(JsonObject response, String prompt) {
        JsonElement versionsValue = response.get("writing_versions");
        if (versionsValue == null || !versionsValue.isJsonArray()) return false;
        for (JsonElement value : versionsValue.getAsJsonArray()) if (value.isJsonObject()) {
            JsonObject row = value.getAsJsonObject();
            if (prompt.equals(string(row, "prompt_id")) && "2".equals(string(row, "version"))) return true;
        }
        return false;
    }

    private String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? "" : value.getAsString();
    }

    private void returnToFeedback() {
        Intent intent = new Intent(this, WritingFeedbackActivity.class);
        intent.putExtra(LessonDetailActivity.EXTRA_ATTEMPT_ID, attemptId);
        startActivity(intent); finish();
    }
}
