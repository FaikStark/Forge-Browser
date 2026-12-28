package com.starkforge.browser;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Takip edilen YouTube kanallarinda yeni video/yayin olunca bildirim. */
public class ChannelJob extends JobService {
    static void schedule(Context c) {
        JobScheduler s = c.getSystemService(JobScheduler.class);
        if (new Store(c).list("channels").length() == 0) { s.cancel(7); return; }
        if (s.getPendingJob(7) != null) return;
        s.schedule(new JobInfo.Builder(7, new ComponentName(c, ChannelJob.class))
                .setPeriodic(15 * 60000).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build());
    }

    /** {adres, baslik} ya da null. */
    static String[] latest(String id) throws Exception {
        String xml = Net.http("https://www.youtube.com/feeds/videos.xml?channel_id=" + id, null);
        int at = xml.indexOf("<entry>");
        if (at < 0) return null;
        String entry = xml.substring(at);
        Matcher link = Pattern.compile("<link[^>]+href=\"(https://[^\"]+)\"").matcher(entry);
        Matcher title = Pattern.compile("<title>([^<]*)</title>").matcher(entry);
        if (!link.find() || !title.find()) return null;
        return new String[]{link.group(1), android.text.Html.fromHtml(title.group(1), 0).toString()};
    }

    @Override public boolean onStartJob(JobParameters params) {
        Store store = new Store(this);
        Net.run(() -> {
            JSONArray list = store.list("channels");
            for (int i = 0; i < list.length(); i++) {
                JSONObject c = list.getJSONObject(i);
                try {
                    String[] v = latest(c.getString("id"));
                    if (v == null || v[0].equals(c.optString("last"))) continue;
                    if (!c.optString("last").isEmpty()) notify(c.optString("name"), v[1], v[0]);
                    c.put("last", v[0]).put("title", v[1]);
                } catch (Exception ignored) {
                    // sonraki turda yine denenir
                }
            }
            store.save("channels", list);
            return null;
        }, (v, e) -> jobFinished(params, false));
        return true;
    }

    private void notify(String name, String title, String url) {
        NotificationManager m = getSystemService(NotificationManager.class);
        m.createNotificationChannel(new NotificationChannel("yt", "YouTube takibi", NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent open = PendingIntent.getActivity(this, url.hashCode(),
                new Intent(Intent.ACTION_VIEW, Uri.parse(url), this, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        m.notify(url.hashCode(), new Notification.Builder(this, "yt").setSmallIcon(R.drawable.ic_star)
                .setContentTitle(name + " yeni video / yayın").setContentText(title).setContentIntent(open).setAutoCancel(true).build());
    }

    @Override public boolean onStopJob(JobParameters params) { return true; }
}
