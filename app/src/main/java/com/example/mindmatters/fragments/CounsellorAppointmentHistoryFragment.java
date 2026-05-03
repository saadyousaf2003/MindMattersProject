package com.example.mindmatters.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.mindmatters.R;
import com.example.mindmatters.adapters.CounsellorAppointmentHistoryAdapter;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class CounsellorAppointmentHistoryFragment extends Fragment {
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final FirebaseAuth auth = FirebaseAuth.getInstance();
    private RecyclerView recyclerView;
    private ProgressBar progressBar;
    private TextView emptyText;

    public CounsellorAppointmentHistoryFragment() {}

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_counsellor_appointment_history, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        recyclerView = view.findViewById(R.id.history_recycler);
        progressBar = view.findViewById(R.id.history_progress);
        emptyText = view.findViewById(R.id.empty_history_text);
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        loadHistory();
    }

    private void loadHistory() {
        if (auth.getCurrentUser() == null) return;
        String uid = auth.getCurrentUser().getUid();

        progressBar.setVisibility(View.VISIBLE);
        emptyText.setVisibility(View.GONE);

        db.collection("appointment_history")
                .whereEqualTo("counsellorId", uid)
                .get()
                .addOnSuccessListener(snapshots -> {
                    List<Map<String, Object>> items = new ArrayList<>();

                    for (QueryDocumentSnapshot doc : snapshots) {
                        String status = doc.getString("status");
                        if ("completed".equals(status)) {
                            Map<String, Object> data = doc.getData();
                            items.add(data);
                        }
                    }

                    items.sort((a, b) -> {
                        String dateA = (String) a.get("appointmentDate");
                        String dateB = (String) b.get("appointmentDate");
                        if (dateA == null || dateB == null) return 0;
                        return dateB.compareTo(dateA);
                    });

                    loadStudentNames(items);
                })
                .addOnFailureListener(e -> {
                    progressBar.setVisibility(View.GONE);
                    emptyText.setVisibility(View.VISIBLE);
                    Toast.makeText(requireContext(),
                            "Failed to load history: " + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                });
    }

    private void loadStudentNames(List<Map<String, Object>> items) {
        if (items.isEmpty()) {
            progressBar.setVisibility(View.GONE);
            emptyText.setVisibility(View.VISIBLE);
            return;
        }

        final int[] remaining = {items.size()};
        for (Map<String, Object> item : items) {
            Object studentIdValue = item.get("studentId");
            if (!(studentIdValue instanceof String) || ((String) studentIdValue).isEmpty()) {
                finishStudentNameLoad(items, --remaining[0]);
                continue;
            }

            String studentId = (String) studentIdValue;
            db.collection("users").document(studentId).get()
                    .addOnSuccessListener(document -> {
                        String name = document.getString("name");
                        if (name != null && !name.isEmpty()) {
                            item.put("studentName", name);
                        }
                        finishStudentNameLoad(items, --remaining[0]);
                    })
                    .addOnFailureListener(e -> finishStudentNameLoad(items, --remaining[0]));
        }
    }

    private void finishStudentNameLoad(List<Map<String, Object>> items, int remaining) {
        if (remaining > 0) return;
        progressBar.setVisibility(View.GONE);
        recyclerView.setAdapter(new CounsellorAppointmentHistoryAdapter(items));
        emptyText.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
    }
}
