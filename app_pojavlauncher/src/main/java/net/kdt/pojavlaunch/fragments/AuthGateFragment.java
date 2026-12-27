package net.kdt.pojavlaunch.fragments;

import android.os.Bundle;
import android.os.CountDownTimer;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.tenkaichi.TenkaichiAccountStore;
import net.kdt.pojavlaunch.tenkaichi.TenkaichiCloudAuth;

public class AuthGateFragment extends Fragment {
    public static final String TAG = "AUTH_GATE_FRAGMENT";

    private boolean mIsRegister = false;
    private boolean mBusy = false;
    private String mChallengeId = "";
    private String mPendingUsername = "";
    private String mPendingPassword = "";
    private boolean mResetCodeSent = false;
    private TextView mBtnResetResend;
    private CountDownTimer mResendTimer;

    private View mAuthTabs;
    private TextView mTabLogin;
    private TextView mTabRegister;
    private TextView mErrorBanner;
    private TextView mInfoBanner;

    private View mFormCredentials;
    private EditText mInputUsername;
    private EditText mInputPassword;
    private View mGroupEmail;
    private EditText mInputEmail;
    private TextView mBtnSubmit;
    private TextView mLinkForgot;

    private View mForm2fa;
    private TextView m2faDesc;
    private EditText mInput2faCode;
    private TextView mBtnVerify2fa;

    private View mFormReset;
    private EditText mInputResetEmail;
    private View mGroupResetConfirm;
    private EditText mInputResetCode;
    private EditText mInputResetNewPassword;
    private TextView mBtnResetAction;

    public AuthGateFragment() {
        super(R.layout.fragment_tk_auth_gate);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mAuthTabs = view.findViewById(R.id.tk_auth_tabs);
        mTabLogin = view.findViewById(R.id.tk_tab_login);
        mTabRegister = view.findViewById(R.id.tk_tab_register);
        mErrorBanner = view.findViewById(R.id.tk_auth_error);
        mInfoBanner = view.findViewById(R.id.tk_auth_info);

        mFormCredentials = view.findViewById(R.id.tk_form_credentials);
        mInputUsername = view.findViewById(R.id.tk_input_username);
        mInputPassword = view.findViewById(R.id.tk_input_password);
        mGroupEmail = view.findViewById(R.id.tk_group_email);
        mInputEmail = view.findViewById(R.id.tk_input_email);
        mBtnSubmit = view.findViewById(R.id.tk_btn_submit_auth);
        mLinkForgot = view.findViewById(R.id.tk_link_forgot);

        mForm2fa = view.findViewById(R.id.tk_form_2fa);
        m2faDesc = view.findViewById(R.id.tk_2fa_desc);
        mInput2faCode = view.findViewById(R.id.tk_input_2fa_code);
        mBtnVerify2fa = view.findViewById(R.id.tk_btn_verify_2fa);

        mFormReset = view.findViewById(R.id.tk_form_reset);
        mInputResetEmail = view.findViewById(R.id.tk_input_reset_email);
        mGroupResetConfirm = view.findViewById(R.id.tk_group_reset_confirm);
        mInputResetCode = view.findViewById(R.id.tk_input_reset_code);
        mInputResetNewPassword = view.findViewById(R.id.tk_input_reset_new_password);
        mBtnResetAction = view.findViewById(R.id.tk_btn_reset_action);
        mBtnResetResend = view.findViewById(R.id.tk_btn_reset_resend);
        mBtnResetResend.setOnClickListener(v -> resendResetCode());

        mTabLogin.setOnClickListener(v -> setMode(false));
        mTabRegister.setOnClickListener(v -> setMode(true));
        mBtnSubmit.setOnClickListener(v -> submitCredentials());
        mLinkForgot.setOnClickListener(v -> showResetForm());
        mBtnVerify2fa.setOnClickListener(v -> submit2fa());
        view.findViewById(R.id.tk_btn_cancel_2fa).setOnClickListener(v -> showCredentialsForm());
        mBtnResetAction.setOnClickListener(v -> submitReset());
        view.findViewById(R.id.tk_btn_cancel_reset).setOnClickListener(v -> showCredentialsForm());

        view.findViewById(R.id.tk_btn_microsoft_login).setOnClickListener(v ->
                Tools.swapFragment(requireActivity(), MicrosoftLoginFragment.class, MicrosoftLoginFragment.TAG, null)
        );

        TextView cancelExisting = view.findViewById(R.id.tk_btn_cancel_auth_existing);
        if (TenkaichiAccountStore.getActiveAccount(requireContext()) != null) {
            cancelExisting.setVisibility(View.VISIBLE);
            cancelExisting.setOnClickListener(v -> {
                if (getActivity() instanceof LauncherActivity) {
                    ((LauncherActivity) getActivity()).onAuthCompleted();
                }
            });
        }

        setMode(false);
    }

    private void setMode(boolean register) {
        mIsRegister = register;
        clearMessages();
        showCredentialsForm();
        int dark = ContextCompat.getColor(requireContext(), R.color.tk_surface_0);
        int muted = ContextCompat.getColor(requireContext(), R.color.tk_text_secondary);

        if (register) {
            mTabRegister.setBackgroundResource(R.drawable.tk_btn_primary);
            mTabRegister.setTextColor(dark);
            mTabLogin.setBackground(null);
            mTabLogin.setTextColor(muted);
            mGroupEmail.setVisibility(View.VISIBLE);
            mLinkForgot.setVisibility(View.GONE);
            mBtnSubmit.setText("Criar Conta");
        } else {
            mTabLogin.setBackgroundResource(R.drawable.tk_btn_primary);
            mTabLogin.setTextColor(dark);
            mTabRegister.setBackground(null);
            mTabRegister.setTextColor(muted);
            mGroupEmail.setVisibility(View.GONE);
            mLinkForgot.setVisibility(View.VISIBLE);
            mBtnSubmit.setText("Entrar");
        }
    }

    private void showCredentialsForm() {
        mAuthTabs.setVisibility(View.VISIBLE);
        mFormCredentials.setVisibility(View.VISIBLE);
        mForm2fa.setVisibility(View.GONE);
        mFormReset.setVisibility(View.GONE);
    }

    private void show2faForm(String maskedEmail) {
        mAuthTabs.setVisibility(View.GONE);
        mFormCredentials.setVisibility(View.GONE);
        mFormReset.setVisibility(View.GONE);
        mForm2fa.setVisibility(View.VISIBLE);
        m2faDesc.setText("Digite o código de 6 dígitos enviado para " + maskedEmail + ".");
        mInput2faCode.setText("");
    }

    private void showResetForm() {
        clearMessages();
        mResetCodeSent = false;
        mAuthTabs.setVisibility(View.GONE);
        mFormCredentials.setVisibility(View.GONE);
        mForm2fa.setVisibility(View.GONE);
        mFormReset.setVisibility(View.VISIBLE);
        mGroupResetConfirm.setVisibility(View.GONE);
        mBtnResetAction.setText("Enviar código");
    }

    private void clearMessages() {
        mErrorBanner.setVisibility(View.GONE);
        mInfoBanner.setVisibility(View.GONE);
    }

    private void showError(String msg) {
        mInfoBanner.setVisibility(View.GONE);
        mErrorBanner.setText(msg);
        mErrorBanner.setVisibility(View.VISIBLE);
    }

    private void showInfo(String msg) {
        mErrorBanner.setVisibility(View.GONE);
        mInfoBanner.setText(msg);
        mInfoBanner.setVisibility(View.VISIBLE);
    }

    private void submitCredentials() {
        if (mBusy) return;
        String username = mInputUsername.getText().toString().trim();
        String password = mInputPassword.getText().toString();
        String email = mInputEmail.getText().toString().trim();

        if (username.length() < 3) {
            showError("Informe um nickname válido (mín. 3 caracteres).");
            return;
        }
        if (password.length() < 4) {
            showError("Informe sua senha (mín. 4 caracteres).");
            return;
        }

        clearMessages();
        mBusy = true;
        mBtnSubmit.setText("Aguarde...");

        new Thread(() -> {
            try {
                TenkaichiCloudAuth.AuthResult res = mIsRegister
                        ? TenkaichiCloudAuth.register(username, password, email)
                        : TenkaichiCloudAuth.login(username, password);
                Tools.runOnUiThread(() -> {
                    mBusy = false;
                    if (!isAdded()) return;
                    mBtnSubmit.setText(mIsRegister ? "Criar Conta" : "Entrar");
                    if (res.requires2fa) {
                        mChallengeId = res.challengeId;
                        mPendingUsername = username;
                        mPendingPassword = password;
                        show2faForm(res.maskedEmail);
                    } else {
                        finishCloudLogin(res, password);
                    }
                });
            } catch (Exception e) {
                Tools.runOnUiThread(() -> {
                    mBusy = false;
                    if (!isAdded()) return;
                    mBtnSubmit.setText(mIsRegister ? "Criar Conta" : "Entrar");
                    showError(e.getMessage() != null ? e.getMessage() : "Erro ao conectar ao servidor.");
                });
            }
        }, "TkAuth").start();
    }

    private void submit2fa() {
        if (mBusy) return;
        String code = mInput2faCode.getText().toString().trim();
        if (code.length() < 4) {
            showError("Digite o código de verificação.");
            return;
        }
        clearMessages();
        mBusy = true;
        mBtnVerify2fa.setText("Verificando...");
        new Thread(() -> {
            try {
                TenkaichiCloudAuth.AuthResult res = TenkaichiCloudAuth.verifyTwoFactor(mChallengeId, code);
                Tools.runOnUiThread(() -> {
                    mBusy = false;
                    if (!isAdded()) return;
                    mBtnVerify2fa.setText("Verificar e Entrar");
                    finishCloudLogin(res, mPendingPassword);
                });
            } catch (Exception e) {
                Tools.runOnUiThread(() -> {
                    mBusy = false;
                    if (!isAdded()) return;
                    mBtnVerify2fa.setText("Verificar e Entrar");
                    showError(e.getMessage() != null ? e.getMessage() : "Código inválido.");
                });
            }
        }, "TkAuth2FA").start();
    }

    private void startResendCountdown() {
        if (mResendTimer != null) mResendTimer.cancel();
        mBtnResetResend.setEnabled(false);
        mResendTimer = new CountDownTimer(60_000, 1_000) {
            @Override public void onTick(long left) {
                mBtnResetResend.setText("Reenviar código em " + (left / 1000) + "s");
            }
            @Override public void onFinish() {
                mBtnResetResend.setEnabled(true);
                mBtnResetResend.setText("Reenviar código");
            }
        }.start();
    }

    private void resendResetCode() {
        if (mBusy) return;
        String email = mInputResetEmail.getText().toString().trim();
        clearMessages();
        mBusy = true;
        mBtnResetResend.setEnabled(false);
        new Thread(() -> {
            try {
                TenkaichiCloudAuth.SimpleResult res = TenkaichiCloudAuth.requestPasswordReset(email);
                Tools.runOnUiThread(() -> {
                    mBusy = false;
                    if (!isAdded()) return;
                    showInfo(res.message);
                    startResendCountdown();
                });
            } catch (Exception e) {
                Tools.runOnUiThread(() -> {
                    mBusy = false;
                    if (!isAdded()) return;
                    mBtnResetResend.setEnabled(true);
                    showError(e.getMessage() != null ? e.getMessage() : "Erro ao reenviar código.");
                });
            }
        }, "TkResetResend").start();
    }

    private void submitReset() {
        if (mBusy) return;
        String email = mInputResetEmail.getText().toString().trim();
        if (email.isEmpty() || !email.contains("@")) {
            showError("Informe um e-mail válido.");
            return;
        }
        clearMessages();
        mBusy = true;
        if (!mResetCodeSent) {
            mBtnResetAction.setText("Enviando...");
            new Thread(() -> {
                try {
                    TenkaichiCloudAuth.SimpleResult res = TenkaichiCloudAuth.requestPasswordReset(email);
                    Tools.runOnUiThread(() -> {
                        mBusy = false;
                        if (!isAdded()) return;
                        mResetCodeSent = true;
                        mGroupResetConfirm.setVisibility(View.VISIBLE);
                        mBtnResetAction.setText("Redefinir senha");
                        showInfo(res.message);
                        startResendCountdown();
                    });
                } catch (Exception e) {
                    Tools.runOnUiThread(() -> {
                        mBusy = false;
                        if (!isAdded()) return;
                        mBtnResetAction.setText("Enviar código");
                        showError(e.getMessage() != null ? e.getMessage() : "Erro ao solicitar código.");
                    });
                }
            }, "TkResetReq").start();
        } else {
            String code = mInputResetCode.getText().toString().trim();
            String newPass = mInputResetNewPassword.getText().toString();
            if (code.length() < 4 || newPass.length() < 4) {
                mBusy = false;
                showError("Preencha o código e a nova senha (mín. 4 caracteres).");
                return;
            }
            mBtnResetAction.setText("Redefinindo...");
            new Thread(() -> {
                try {
                    TenkaichiCloudAuth.AuthResult res = TenkaichiCloudAuth.confirmPasswordReset(email, code, newPass);
                    Tools.runOnUiThread(() -> {
                        mBusy = false;
                        if (!isAdded()) return;
                        finishCloudLogin(res, newPass);
                    });
                } catch (Exception e) {
                    Tools.runOnUiThread(() -> {
                        mBusy = false;
                        if (!isAdded()) return;
                        mBtnResetAction.setText("Redefinir senha");
                        showError(e.getMessage() != null ? e.getMessage() : "Falha ao redefinir senha.");
                    });
                }
            }, "TkResetConfirm").start();
        }
    }

    private void finishCloudLogin(TenkaichiCloudAuth.AuthResult res, String password) {
        TenkaichiAccountStore.saveCloudAccount(
                requireContext(),
                res.username,
                res.uuid,
                password,
                res.token,
                res.hasEmail,
                res.maskedEmail,
                res.twoFactorEnabled
        );
        if (getActivity() instanceof LauncherActivity) {
            ((LauncherActivity) getActivity()).onAuthCompleted();
        }
    }
}
