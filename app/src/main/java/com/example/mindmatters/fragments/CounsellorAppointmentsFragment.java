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
import com.example.mindmatters.activities.CounsellorHomeActivity;
import com.example.mindmatters.adapters.CounsellorAppointmentAdapter;
import com.example.mindmatters.classes.Appointment;
import com.example.mindmatters.utils.AppointmentHistoryHelper;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Counsellor tab fragment that loads and displays upcoming appointments booked by students.
 */
public class CounsellorAppointmentsFragment extends Fragment {
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final FirebaseAuth auth = FirebaseAuth.getInstance();
    private CounsellorAppointmentAdapter adapter;
    private ProgressBar progressBar;
    private TextView emptyText;

    // Required empty constructor for fragment recreation.
    public CounsellorAppointmentsFragment() {
    }

    @Nullable
    @Override
    // Inflates the counsellor appointments tab layout.
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_counsellor_appointments, container, false);
    }

    @Override
    // Sets up the appointment list and its card actions.
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        RecyclerView recyclerView = view.findViewById(R.id.counsellor_appointments_recycler);
        progressBar = view.findViewById(R.id.counsellor_appointments_progress);
        emptyText = view.findViewById(R.id.empty_counsellor_appointments_text);
        adapter = new CounsellorAppointmentAdapter((appointment, studentName) -> {
            if (getActivity() instanceof CounsellorHomeActivity) {
                ((CounsellorHomeActivity) getActivity()).openAppointmentDetails(appointment, studentName);
            }
        });
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        recyclerView.setAdapter(adapter);
    }

    @Override
    // Refreshes the list whenever the fragment resumes.
    public void onResume() {
        super.onResume();
        loadAppointments();
    }

    // Loads the current counsellor's booked appointments from Firestore.
    private void loadAppointments() {
        if (auth.getCurrentUser() == null) {
            emptyText.setVisibility(View.VISIBLE);
            return;
        }
        progressBar.setVisibility(View.VISIBLE);
        emptyText.setVisibility(View.GONE);
        db.collection("appointments")
                .whereEqualTo("counsellorId", auth.getCurrentUser().getUid())
                .whereEqualTo("status", "BOOKED")
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    List<Appointment> appointments = new ArrayList<>();
                    for (com.google.firebase.firestore.DocumentSnapshot document : queryDocumentSnapshots.getDocuments()) {
                        if (AppointmentHistoryHelper.isPast(document)) {
                            AppointmentHistoryHelper.archiveAndDelete(document.getId(), "completed");
                            continue;
                        }
                        Appointment appointment = document.toObject(Appointment.class);
                        if (appointment != null) appointments.add(appointment);
                    }
                    appointments.sort(Comparator
                            .comparing(Appointment::getAppointmentDate)
                            .thenComparing(Appointment::getStartTime));
                    loadStudentNames(appointments);
                })
                .addOnFailureListener(e -> {
                    progressBar.setVisibility(View.GONE);
                    emptyText.setVisibility(View.VISIBLE);
                    Toast.makeText(requireContext(), "Failed to load appointments.", Toast.LENGTH_SHORT).show();
                });
    }

    // Loads the student names displayed on counsellor appointment cards.
    private void loadStudentNames(List<Appointment> appointments) {
        Map<String, String> names = new HashMap<>();
        if (appointments.isEmpty()) {
            progressBar.setVisibility(View.GONE);
            adapter.submitList(appointments, names);
            emptyText.setVisibility(View.VISIBLE);
            return;
        }
        final int[] remaining = {appointments.size()};
        for (Appointment appointment : appointments) {
            String studentId = appointment.getStudentId();
            if (studentId == null || studentId.isEmpty()) {
                finishNameLoad(appointments, names, --remaining[0]);
                continue;
            }
            db.collection("users").document(studentId).get()
                    .addOnSuccessListener(document -> {
                        String name = document.getString("name");
                        if (name != null) names.put(studentId, name);
                        finishNameLoad(appointments, names, --remaining[0]);
                    })
                    .addOnFailureListener(e -> finishNameLoad(appointments, names, --remaining[0]));
        }
    }

    // Updates the adapter once all student names have loaded.
    private void finishNameLoad(List<Appointment> appointments, Map<String, String> names, int remaining) {
        if (remaining > 0) return;
        progressBar.setVisibility(View.GONE);
        adapter.submitList(appointments, names);
        emptyText.setVisibility(appointments.isEmpty() ? View.VISIBLE : View.GONE);
    }
}
