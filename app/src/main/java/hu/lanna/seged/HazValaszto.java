package hu.lanna.seged;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Kereshető házlista ablak (jegyzet és névsor közös). A választott ház nevét adja vissza; "" = nincs ház. */
final class HazValaszto {
    private HazValaszto() {}

    static void mutat(Activity a, Consumer<String> valasztott) {
        List<String> minden = Tar.hazak(a);
        LinearLayout doboz = new LinearLayout(a);
        doboz.setOrientation(LinearLayout.VERTICAL);
        int p = Kinezet.dp(a, 16);
        doboz.setPadding(p, Kinezet.dp(a, 8), p, 0);
        EditText szuro = new EditText(a);
        szuro.setSingleLine(true);
        doboz.addView(szuro);
        ListView lista = new ListView(a);
        List<String> lathato = new ArrayList<>();
        ArrayAdapter<String> ad = new ArrayAdapter<>(a, android.R.layout.simple_list_item_1, lathato);
        lista.setAdapter(ad);
        doboz.addView(lista, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Kinezet.dp(a, 380)));

        Runnable szur = () -> {
            String s = szuro.getText().toString().trim().toLowerCase(Locale.ROOT);
            lathato.clear();
            if (s.isEmpty()) lathato.add("Nincs ház");
            for (String x : minden) if (s.isEmpty() || x.toLowerCase(Locale.ROOT).contains(s)) lathato.add(x);
            ad.notifyDataSetChanged();
        };
        szur.run();
        szuro.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int x, int y, int z) { }
            @Override public void onTextChanged(CharSequence s, int x, int y, int z) { szur.run(); }
            @Override public void afterTextChanged(Editable s) { }
        });
        AlertDialog d = new AlertDialog.Builder(a).setTitle("Ház").setView(doboz).create();
        lista.setOnItemClickListener((pa, v, i, id) -> {
            String val = lathato.get(i);
            valasztott.accept("Nincs ház".equals(val) && szuro.getText().toString().trim().isEmpty() ? "" : val);
            d.dismiss();
        });
        d.show();
    }
}
