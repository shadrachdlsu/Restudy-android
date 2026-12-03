package com.example.restudy;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

/** Adapter for the history list: one item_session.xml per saved session. */
public class SessionAdapter extends RecyclerView.Adapter<SessionViewHolder> {

    private final List<LockdownSession> sessions;

    public SessionAdapter(List<LockdownSession> sessions) {
        this.sessions = sessions;
    }

    @NonNull
    @Override
    public SessionViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_session, parent, false);
        return new SessionViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull SessionViewHolder holder, int position) {
        holder.bindData(sessions.get(position));
    }

    @Override
    public int getItemCount() {
        return sessions.size();
    }
}
