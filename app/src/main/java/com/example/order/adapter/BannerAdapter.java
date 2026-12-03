package com.example.order.adapter;



import android.view.ViewGroup;

import android.widget.ImageView;

import androidx.annotation.NonNull;

import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;

import com.example.order.R;

import com.example.order.bean.BannerBean;

import java.util.ArrayList;

import java.util.List;



public class BannerAdapter extends RecyclerView.Adapter<BannerAdapter.Holder> {

    public interface OnBannerClickListener { void onBannerClick(int shopId); }

    private final List<BannerBean> items = new ArrayList<>();

    private final OnBannerClickListener listener;

    public BannerAdapter(OnBannerClickListener listener) { this.listener = listener; }

    public void setData(List<BannerBean> data) {

        items.clear();

        if (data != null) items.addAll(data);

        notifyDataSetChanged();

    }

    @NonNull @Override

    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {

        ImageView image = new ImageView(parent.getContext());

        image.setLayoutParams(new ViewGroup.LayoutParams(-1, -1));

        image.setScaleType(ImageView.ScaleType.CENTER_CROP);

        return new Holder(image);

    }

    @Override public void onBindViewHolder(@NonNull Holder holder, int position) {

        BannerBean banner = items.get(position);

        holder.image.setContentDescription("店铺广告 " + (position + 1));

        Glide.with(holder.image.getContext()).load(banner.getImageUrl())

                .placeholder(R.drawable.image_placeholder)
                .error(R.drawable.image_error).centerCrop().into(holder.image);

        holder.image.setOnClickListener(v -> listener.onBannerClick(banner.getShopId()));

    }

    @Override public int getItemCount() { return items.size(); }

    static class Holder extends RecyclerView.ViewHolder {

        final ImageView image;

        Holder(ImageView image) { super(image); this.image = image; }

    }

}

