package com.example.shelflife;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.shelflife.data.ExpiryItem;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.ArrayList;
import java.util.List;

public class ExpiryAdapter extends RecyclerView.Adapter<ExpiryAdapter.ExpiryViewHolder> {

    public interface OnItemConsumeListener {
        void onItemConsume(ExpiryItem item);
    }

    private final Context context;
    private final List<ExpiryItem> displayedList = new ArrayList<>();
    private List<ExpiryItem> masterList = new ArrayList<>();
    private String currentQuery = "";
    private String currentCategory = "All";
    private OnItemConsumeListener consumeListener;

    public ExpiryAdapter(Context context) {
        this.context = context;
    }

    public void setOnItemConsumeListener(OnItemConsumeListener listener) {
        this.consumeListener = listener;
    }

    public void setItems(List<ExpiryItem> items) {
        this.masterList = items != null ? items : new ArrayList<>();
        applyFilter();
    }

    public void setFilterQuery(String query) {
        this.currentQuery = query != null ? query.trim().toLowerCase() : "";
        applyFilter();
    }

    public void setFilterCategory(String category) {
        this.currentCategory = category != null ? category : "All";
        applyFilter();
    }

    private void applyFilter() {
        displayedList.clear();
        for (ExpiryItem item : masterList) {
            boolean matchesCategory = currentCategory.equalsIgnoreCase("All") ||
                    item.getCategory().equalsIgnoreCase(currentCategory);
            boolean matchesQuery = currentQuery.isEmpty() ||
                    item.getItemName().toLowerCase().contains(currentQuery);

            if (matchesCategory && matchesQuery) {
                displayedList.add(item);
            }
        }
        notifyDataSetChanged();
    }

    public boolean isDisplayedEmpty() {
        return displayedList.isEmpty();
    }

    public ExpiryItem getItemAt(int position) {
        if (position >= 0 && position < displayedList.size()) {
            return displayedList.get(position);
        }
        return null;
    }

    @NonNull
    @Override
    public ExpiryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_expiry_card, parent, false);
        return new ExpiryViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ExpiryViewHolder holder, int position) {
        ExpiryItem item = displayedList.get(position);
        holder.tvItemName.setText(item.getItemName());
        holder.tvCategory.setText(item.getCategory());

        long now = System.currentTimeMillis();
        long remaining = item.getExpiryTimestamp() - now;
        long days = remaining / (1000 * 60 * 60 * 24);

        ExpiryViewModel.Urgency urgency = ExpiryViewModel.getUrgency(item.getExpiryTimestamp());

        int colorRes;
        int progressValue;

        if (urgency == ExpiryViewModel.Urgency.EXPIRED) {
            colorRes = R.color.rose_expired;
            holder.tvDays.setText(remaining < 0 && Math.abs(days) > 0 ? Math.abs(days) + " Days Expired" : "Expired");
            progressValue = 100;
        } else if (urgency == ExpiryViewModel.Urgency.EXPIRING_SOON) {
            colorRes = R.color.amber_warning;
            holder.tvDays.setText(days <= 0 ? "Expiring Today" : days + " Days Left");
            progressValue = (int) (100 - (days / 7.0 * 100));
        } else {
            colorRes = R.color.mint_accent;
            holder.tvDays.setText(days + " Days Left");
            progressValue = (int) Math.max(10, Math.min(100, (days / 30.0 * 100)));
        }

        int color = ContextCompat.getColor(context, colorRes);
        holder.card.setStrokeColor(color);
        holder.tvDays.setTextColor(color);
        holder.progress.setIndicatorColor(color);
        holder.progress.setProgress(Math.max(5, Math.min(100, progressValue)));

        holder.btnConsume.setOnClickListener(v -> {
            if (consumeListener != null) {
                consumeListener.onItemConsume(item);
            }
        });
    }

    @Override
    public int getItemCount() {
        return displayedList.size();
    }

    static class ExpiryViewHolder extends RecyclerView.ViewHolder {
        TextView tvItemName, tvCategory, tvDays;
        MaterialCardView card;
        LinearProgressIndicator progress;
        MaterialButton btnConsume;

        public ExpiryViewHolder(@NonNull View itemView) {
            super(itemView);
            tvItemName = itemView.findViewById(R.id.tvItemName);
            tvCategory = itemView.findViewById(R.id.tvCategory);
            tvDays = itemView.findViewById(R.id.tvDays);
            card = itemView.findViewById(R.id.expiryCard);
            progress = itemView.findViewById(R.id.progressIndicator);
            btnConsume = itemView.findViewById(R.id.btnConsume);
        }
    }
}
