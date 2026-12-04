package com.example.bl_mesh_msg.ui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.bl_mesh_msg.R;
import com.example.bl_mesh_msg.database.AppDatabase;
import com.example.bl_mesh_msg.database.MessageEntity;
import com.example.bl_mesh_msg.mesh.MeshManager;
import com.example.bl_mesh_msg.model.Message;
import com.example.bl_mesh_msg.utils.Constants;
import com.example.bl_mesh_msg.utils.SessionManager;

import java.util.List;

public class ChatActivity extends AppCompatActivity {

    public static final String EXTRA_TARGET_ID = "target_employee_id";
    public static final String EXTRA_TARGET_NAME = "target_employee_name";

    private String targetId;
    private String targetName;
    private String myEmployeeId;
    private String myFullName;

    private AppDatabase database;
    private MeshManager meshManager;
    private ChatBubbleAdapter adapter;

    private RecyclerView rvChatMessages;
    private EditText etChatInput;

    private final BroadcastReceiver chatUpdateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            loadConversationHistory();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat);

        SessionManager session = new SessionManager(this);
        myEmployeeId = session.getEmployeeId();
        myFullName = session.getFullName();

        targetId = getIntent().getStringExtra(EXTRA_TARGET_ID);
        targetName = getIntent().getStringExtra(EXTRA_TARGET_NAME);
        if (targetId == null || targetId.isEmpty()) {
            targetId = Constants.BROADCAST_ID;
        }
        if (targetName == null || targetName.isEmpty()) {
            targetName = Constants.BROADCAST_ID.equalsIgnoreCase(targetId)
                    ? "Company-Wide Broadcast"
                    : targetId;
        }

        database = AppDatabase.getInstance(this);
        meshManager = MeshManager.getInstance(this);

        TextView tvChatTitle = findViewById(R.id.tvChatTitle);
        TextView tvChatSubtitle = findViewById(R.id.tvChatSubtitle);
        Button btnChatBack = findViewById(R.id.btnChatBack);
        Button btnChatSend = findViewById(R.id.btnChatSend);
        rvChatMessages = findViewById(R.id.rvChatMessages);
        etChatInput = findViewById(R.id.etChatInput);

        tvChatTitle.setText(targetName);
        if (Constants.BROADCAST_ID.equalsIgnoreCase(targetId)) {
            tvChatSubtitle.setText("ALL NODES • Multi-Hop Broadcast Channel");
        } else {
            tvChatSubtitle.setText("ID: " + targetId + " • Direct & Multi-Hop Mesh");
        }

        adapter = new ChatBubbleAdapter(myEmployeeId);
        LinearLayoutManager layoutManager = new LinearLayoutManager(this);
        layoutManager.setStackFromEnd(true);
        rvChatMessages.setLayoutManager(layoutManager);
        rvChatMessages.setAdapter(adapter);

        btnChatBack.setOnClickListener(v -> finish());
        btnChatSend.setOnClickListener(v -> sendCurrentMessage());

        loadConversationHistory();
    }

    private void sendCurrentMessage() {
        String text = etChatInput.getText().toString().trim();
        if (TextUtils.isEmpty(text)) return;

        Message outbound = new Message(
                myEmployeeId,
                myFullName,
                targetId,
                text,
                Constants.DEFAULT_TTL
        );

        meshManager.sendMessage(outbound);
        etChatInput.setText("");
        loadConversationHistory();
    }

    private void loadConversationHistory() {
        List<MessageEntity> history;
        if (Constants.BROADCAST_ID.equalsIgnoreCase(targetId)) {
            history = database.messageDao().getBroadcastMessages();
        } else {
            // Send READ acknowledgements to the host whenever their messages are viewed
            meshManager.sendReadReceiptsForPeer(targetId);
            history = database.messageDao().getConversation(myEmployeeId, targetId);
        }

        adapter.setMessages(history);
        if (!history.isEmpty()) {
            rvChatMessages.scrollToPosition(history.size() - 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter();
        filter.addAction(Constants.ACTION_MESSAGE_RECEIVED);
        filter.addAction(Constants.ACTION_AUDIT_UPDATED);
        ContextCompat.registerReceiver(this, chatUpdateReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
        loadConversationHistory();
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(chatUpdateReceiver);
        } catch (IllegalArgumentException ignored) {
        }
    }
}