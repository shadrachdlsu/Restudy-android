package com.example.restudy;

import android.content.res.ColorStateList;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

/** Holds the views of one history entry (item_session.xml) and fills them from a session. */
public class SessionViewHolder extends RecyclerView.ViewHolder {

    private final TextView txtDate, txtStatus, txtDuration, txtChanges, txtDetails;

    public SessionViewHolder(View itemView) {
        super(itemView);
        txtDate = itemView.findViewById(R.id.txtDate);
        txtStatus = itemView.findViewById(R.id.txtStatus);
        txtDuration = itemView.findViewById(R.id.txtDuration);
        txtChanges = itemView.findViewById(R.id.txtChanges);
        txtDetails = itemView.findViewById(R.id.txtDetails);
    }

    public void bindData(LockdownSession session) {
        txtDate.setText(Format.dateTime(session.getCreatedAt()));

        // Green pill for completed, brown pill for ended early
        int pillColor = session.isCompleted() ? R.color.positive_container : R.color.burnout_container;
        int textColor = session.isCompleted() ? R.color.positive : R.color.burnout_icon;
        txtStatus.setText(session.isCompleted() ? "Completed" : "Ended early");
        txtStatus.setBackgroundTintList(ColorStateList.valueOf(
                ContextCompat.getColor(itemView.getContext(), pillColor)));
        txtStatus.setTextColor(ContextCompat.getColor(itemView.getContext(), textColor));

        txtDuration.setText(Format.clock(session.getActualSeconds()) + " of "
                + Format.clock(session.getPlannedMinutes() * 60)
                + " · Studied " + Format.hours(session.getStudyMinutes()));

        txtChanges.setText("Stress " + Format.change(session.getBeforeStress(), session.getAfterStress())
                + " · Mood " + Format.change(session.getBeforeMood(), session.getAfterMood())
                + " · Burnout " + Format.change(session.getBeforeBurnout(), session.getAfterBurnout()));

        // Interruption reason and quick reset, only the ones that apply
        StringBuilder details = new StringBuilder();
        if (session.getInterruptReason() != null) {
            details.append("Interrupted by: ").append(session.getInterruptReason());
        }
        if (session.getResetUsed() != null) {
            if (details.length() > 0) details.append(" · ");
            details.append("Quick reset: ").append(session.getResetUsed());
        }
        txtDetails.setText(details.toString());
        txtDetails.setVisibility(details.length() > 0 ? View.VISIBLE : View.GONE);
    }
}
