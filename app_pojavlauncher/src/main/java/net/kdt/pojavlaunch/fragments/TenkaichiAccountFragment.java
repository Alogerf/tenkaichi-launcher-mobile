package net.kdt.pojavlaunch.fragments;

import android.content.Context;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.tenkaichi.TenkaichiAccountStore;
import net.kdt.pojavlaunch.tenkaichi.TenkaichiCloudAuth;

public class TenkaichiAccountFragment extends Fragment {
    public static final String TAG = "TK_ACCOUNT_FRAGMENT";

    private TenkaichiAccountStore.AccountMeta mMeta;
    private TextView mEmailStatus;
    private TextView m2faStatus;
    private TextView mFeedback;
    private TextView mBtn2fa;

    public TenkaichiAccountFragment() {
        super(R.layout.fragment_tk_account);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mMeta = TenkaichiAccountStore.getActiveMeta(requireContext());
        if (mMeta == null) {
            if (getActivity() instanceof LauncherActivity) {
                ((LauncherActivity) getActivity()).showAuthGate();
            }
            return;
        }

        TextView username = view.findViewById(R.id.tk_acc_username);
        TextView badge = view.findViewById(R.id.tk_acc_badge);
        TextView uuid = view.findViewById(R.id.tk_acc_uuid);
        View securityCard = view.findViewById(R.id.tk_acc_security_card);

        mEmailStatus = view.findViewById(R.id.tk_acc_email_status);
        m2faStatus = view.findViewById(R.id.tk_acc_2fa_status);
        mFeedback = view.findViewById(R.id.tk_acc_feedback);
        mBtn2fa = view.findViewById(R.id.tk_btn_acc_2fa);

        username.setText(mMeta.username);
        uuid.setText("UUID: " + (mMeta.uuid.isEmpty() ? "-" : mMeta.uuid));

        boolean isMsa = "msa".equals(mMeta.mode);
        if (isMsa) {
            badge.setText("ORIGINAL");
            badge.setBackgroundResource(R.drawable.tk_badge_emerald);
            badge.setTextColor(ContextCompat.getColor(requireContext(), R.color.tk_emerald));
            securityCard.setVisibility(View.GONE);
        } else {
            badge.setText("PIRATA");
            badge.setBackgroundResource(R.drawable.tk_badge_amber);
            badge.setTextColor(ContextCompat.getColor(requireContext(), R.color.tk_accent));
            securityCard.setVisibility(View.VISIBLE);
            bindSecurityLabels();
            refreshSecurityStatus();
        }

        view.findViewById(R.id.tk_btn_acc_email).setOnClickListener(v -> showEmailDialog());
        mBtn2fa.setOnClickListener(v -> show2faDialog());
        view.findViewById(R.id.tk_btn_acc_change_pass).setOnClickListener(v -> showChangePasswordDialog());
        view.findViewById(R.id.tk_btn_acc_delete).setOnClickListener(v -> showDeleteAccountDialog());
        view.findViewById(R.id.tk_btn_switch_account).setOnClickListener(v -> {
            if (getActivity() instanceof LauncherActivity) {
                ((LauncherActivity) getActivity()).showAuthGate();
            }
        });
        view.findViewById(R.id.tk_btn_logout).setOnClickListener(v -> {
            TenkaichiAccountStore.logoutActive(requireContext());
            if (getActivity() instanceof LauncherActivity) {
                ((LauncherActivity) getActivity()).showAuthGate();
            }
        });
    }

    private void bindSecurityLabels() {
        if (mMeta == null || !isAdded()) return;
        mEmailStatus.setText(mMeta.hasEmail
                ? "E-mail: " + (mMeta.maskedEmail.isEmpty() ? "vinculado" : mMeta.maskedEmail)
                : "E-mail: não vinculado");
        m2faStatus.setText(mMeta.twoFactorEnabled ? "2FA: Ativado" : "2FA: Desativado");
        mBtn2fa.setText(mMeta.twoFactorEnabled ? "Desativar 2FA" : "Ativar 2FA");
    }

    private void refreshSecurityStatus() {
        if (mMeta == null || mMeta.serverPassword.isEmpty()) {
            bindSecurityLabels();
            return;
        }
        final Context appCtx = requireContext().getApplicationContext();
        new Thread(() -> {
            try {
                TenkaichiCloudAuth.SecurityStatus s =
                        TenkaichiCloudAuth.getSecurityStatus(mMeta.username, mMeta.serverPassword);
                Tools.runOnUiThread(() -> {
                    mMeta.hasEmail = s.hasEmail;
                    mMeta.maskedEmail = s.maskedEmail;
                    mMeta.twoFactorEnabled = s.twoFactorEnabled;
                    TenkaichiAccountStore.updateSecurityMeta(
                            appCtx, mMeta.username, s.hasEmail, s.maskedEmail, s.twoFactorEnabled
                    );
                    if (!isAdded()) return;
                    bindSecurityLabels();
                });
            } catch (Exception ignored) {}
        }, "TkSecStatus").start();
    }

    private void showFeedback(String msg, boolean ok) {
        mFeedback.setText(msg);
        mFeedback.setBackgroundResource(ok ? R.drawable.tk_badge_emerald : R.drawable.tk_badge_rose);
        mFeedback.setTextColor(ContextCompat.getColor(requireContext(), ok ? R.color.tk_emerald : R.color.tk_rose));
        mFeedback.setVisibility(View.VISIBLE);
    }

    private void showEmailDialog() {
        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        int p = Math.round(16 * getResources().getDisplayMetrics().density);
        layout.setPadding(p, p, p, 0);

        EditText passInput = new EditText(requireContext());
        passInput.setHint("Senha atual");
        passInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        if (mMeta != null && !mMeta.serverPassword.isEmpty()) passInput.setText(mMeta.serverPassword);
        layout.addView(passInput);

        EditText emailInput = new EditText(requireContext());
        emailInput.setHint("Novo e-mail");
        emailInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        layout.addView(emailInput);

        new AlertDialog.Builder(requireContext())
                .setTitle(mMeta.hasEmail ? "Alterar E-mail" : "Vincular E-mail")
                .setView(layout)
                .setPositiveButton("Confirmar", (d, w) -> {
                    String pass = passInput.getText().toString();
                    String email = emailInput.getText().toString().trim();
                    if (pass.isEmpty() || !email.contains("@")) {
                        showFeedback("Preencha a senha e um e-mail válido.", false);
                        return;
                    }
                    final Context appCtx = requireContext().getApplicationContext();
                    new Thread(() -> {
                        try {
                            if (!mMeta.hasEmail) {
                                TenkaichiCloudAuth.AuthResult r = TenkaichiCloudAuth.linkEmail(mMeta.username, pass, email);
                                Tools.runOnUiThread(() -> {
                                    mMeta.hasEmail = true;
                                    mMeta.maskedEmail = r.maskedEmail;
                                    TenkaichiAccountStore.updateSecurityMeta(
                                            appCtx, mMeta.username, true, r.maskedEmail, mMeta.twoFactorEnabled
                                    );
                                    if (!isAdded()) return;
                                    bindSecurityLabels();
                                    showFeedback("E-mail vinculado com sucesso.", true);
                                });
                            } else {
                                TenkaichiCloudAuth.SimpleResult r =
                                        TenkaichiCloudAuth.requestEmailChange(mMeta.username, pass, email);
                                Tools.runOnUiThread(() -> {
                                    if (!isAdded()) return;
                                    showConfirmEmailCodeDialog(pass, email, r.maskedEmail);
                                });
                            }
                        } catch (Exception e) {
                            Tools.runOnUiThread(() -> {
                                if (!isAdded()) return;
                                showFeedback(e.getMessage() != null ? e.getMessage() : "Falha ao atualizar e-mail.", false);
                            });
                        }
                    }, "TkEmailLink").start();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showConfirmEmailCodeDialog(String pass, String newEmail, String masked) {
        EditText codeInput = new EditText(requireContext());
        codeInput.setHint("Código de 6 dígitos");
        codeInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        new AlertDialog.Builder(requireContext())
                .setTitle("Confirmar E-mail")
                .setMessage("Digite o código enviado para " + masked + ".")
                .setView(codeInput)
                .setPositiveButton("Confirmar", (d, w) -> {
                    String code = codeInput.getText().toString().trim();
                    final Context appCtx = requireContext().getApplicationContext();
                    new Thread(() -> {
                        try {
                            TenkaichiCloudAuth.SimpleResult r =
                                    TenkaichiCloudAuth.confirmEmailChange(mMeta.username, pass, newEmail, code);
                            Tools.runOnUiThread(() -> {
                                mMeta.hasEmail = true;
                                mMeta.maskedEmail = r.maskedEmail;
                                TenkaichiAccountStore.updateSecurityMeta(
                                        appCtx, mMeta.username, true, r.maskedEmail, mMeta.twoFactorEnabled
                                );
                                if (!isAdded()) return;
                                bindSecurityLabels();
                                showFeedback("E-mail atualizado.", true);
                            });
                        } catch (Exception e) {
                            Tools.runOnUiThread(() -> {
                                if (!isAdded()) return;
                                showFeedback(e.getMessage() != null ? e.getMessage() : "Código inválido.", false);
                            });
                        }
                    }, "TkEmailConfirm").start();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void show2faDialog() {
        boolean nextState = !mMeta.twoFactorEnabled;
        EditText passInput = new EditText(requireContext());
        passInput.setHint("Senha atual");
        passInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        if (mMeta != null && !mMeta.serverPassword.isEmpty()) passInput.setText(mMeta.serverPassword);

        new AlertDialog.Builder(requireContext())
                .setTitle(nextState ? "Ativar 2FA" : "Desativar 2FA")
                .setView(passInput)
                .setPositiveButton("Confirmar", (d, w) -> {
                    String pass = passInput.getText().toString();
                    final Context appCtx = requireContext().getApplicationContext();
                    new Thread(() -> {
                        try {
                            TenkaichiCloudAuth.SimpleResult r =
                                    TenkaichiCloudAuth.toggleTwoFactor(mMeta.username, pass, nextState);
                            Tools.runOnUiThread(() -> {
                                mMeta.twoFactorEnabled = r.twoFactorEnabled;
                                TenkaichiAccountStore.updateSecurityMeta(
                                        appCtx, mMeta.username, mMeta.hasEmail, mMeta.maskedEmail, r.twoFactorEnabled
                                );
                                if (!isAdded()) return;
                                bindSecurityLabels();
                                showFeedback(r.twoFactorEnabled ? "2FA ativado." : "2FA desativado.", true);
                            });
                        } catch (Exception e) {
                            Tools.runOnUiThread(() -> {
                                if (!isAdded()) return;
                                showFeedback(e.getMessage() != null ? e.getMessage() : "Erro ao alterar 2FA.", false);
                            });
                        }
                    }, "Tk2FAToggle").start();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showChangePasswordDialog() {
        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        int p = Math.round(16 * getResources().getDisplayMetrics().density);
        layout.setPadding(p, p, p, 0);

        EditText curInput = new EditText(requireContext());
        curInput.setHint("Senha atual");
        curInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        if (mMeta != null && !mMeta.serverPassword.isEmpty()) curInput.setText(mMeta.serverPassword);
        layout.addView(curInput);

        EditText newInput = new EditText(requireContext());
        newInput.setHint("Nova senha (mín. 4 caracteres)");
        newInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        layout.addView(newInput);

        new AlertDialog.Builder(requireContext())
                .setTitle("Alterar Senha")
                .setView(layout)
                .setPositiveButton("Salvar", (d, w) -> {
                    String cur = curInput.getText().toString();
                    String next = newInput.getText().toString();
                    if (cur.isEmpty() || next.length() < 4) {
                        showFeedback("Informe a senha atual e uma nova senha (mín. 4 caracteres).", false);
                        return;
                    }
                    final Context appCtx = requireContext().getApplicationContext();
                    new Thread(() -> {
                        try {
                            TenkaichiCloudAuth.changePassword(mMeta.username, cur, next);
                            TenkaichiAccountStore.updateSavedPassword(appCtx, mMeta.username, next);
                            Tools.runOnUiThread(() -> {
                                if (!isAdded()) return;
                                mMeta.serverPassword = next;
                                showFeedback("Senha alterada com sucesso.", true);
                            });
                        } catch (Exception e) {
                            Tools.runOnUiThread(() -> {
                                if (!isAdded()) return;
                                showFeedback(e.getMessage() != null ? e.getMessage() : "Erro ao alterar senha.", false);
                            });
                        }
                    }, "TkChangePass").start();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showDeleteAccountDialog() {
        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        int p = Math.round(16 * getResources().getDisplayMetrics().density);
        layout.setPadding(p, p, p, 0);

        EditText passInput = new EditText(requireContext());
        passInput.setHint("Sua senha");
        passInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        layout.addView(passInput);

        EditText confirmInput = new EditText(requireContext());
        confirmInput.setHint("Digite seu nick (" + mMeta.username + ") para confirmar");
        layout.addView(confirmInput);

        new AlertDialog.Builder(requireContext())
                .setTitle("Excluir Conta Permanentemente")
                .setMessage("Essa ação remove sua conta do banco de dados e não pode ser desfeita.")
                .setView(layout)
                .setPositiveButton("Excluir", (d, w) -> {
                    String pass = passInput.getText().toString();
                    String confirm = confirmInput.getText().toString().trim();
                    if (pass.isEmpty() || !confirm.equalsIgnoreCase(mMeta.username)) {
                        showFeedback("Senha ou confirmação de nickname incorreta.", false);
                        return;
                    }
                    final Context appCtx = requireContext().getApplicationContext();
                    new Thread(() -> {
                        try {
                            TenkaichiCloudAuth.deleteAccount(mMeta.username, pass, confirm);
                            TenkaichiAccountStore.removeAccount(appCtx, mMeta.username);
                            Tools.runOnUiThread(() -> {
                                if (!isAdded()) return;
                                if (getActivity() instanceof LauncherActivity) {
                                    ((LauncherActivity) getActivity()).showAuthGate();
                                }
                            });
                        } catch (Exception e) {
                            Tools.runOnUiThread(() -> {
                                if (!isAdded()) return;
                                showFeedback(e.getMessage() != null ? e.getMessage() : "Erro ao excluir conta.", false);
                            });
                        }
                    }, "TkDeleteAcc").start();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }
}
