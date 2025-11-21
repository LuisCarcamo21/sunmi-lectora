package com.sunmip3rn.sunmi;

import android.os.Bundle;
import android.os.RemoteException;
import android.util.Log;

import androidx.annotation.NonNull;

import com.facebook.react.bridge.Arguments;
import com.facebook.react.bridge.Promise;
import com.facebook.react.bridge.ReactApplicationContext;
import com.facebook.react.bridge.ReactContextBaseJavaModule;
import com.facebook.react.bridge.ReactMethod;
import com.facebook.react.bridge.WritableMap;
import com.sm.sdk.demo.wrapper.CheckCardCallbackV2Wrapper;
import com.sunmi.pay.hardware.aidlv2.AidlConstantsV2;
import com.sunmi.pay.hardware.aidlv2.bean.EMVCandidateV2;
import com.sunmi.pay.hardware.aidlv2.emv.EMVListenerV2;
import com.sunmi.pay.hardware.aidlv2.emv.EMVOptV2;
import com.sunmi.pay.hardware.aidlv2.readcard.CheckCardCallbackV2;
import com.sunmi.pay.hardware.aidlv2.readcard.ReadCardOptV2;

/**
 * Módulo nativo Sunmi para React Native.
 * Soporta detección de tarjeta MAG, IC y NFC usando ReadCardOptV2.
 */
public class SunmiCardModule extends ReactContextBaseJavaModule {

    private static final String TAG = "SunmiP3RN-IC";

    private final ReactApplicationContext reactContext;
    private ReadCardOptV2 readCardOptV2;
    private EMVOptV2 emvOptV2;
    private CheckCardCallbackV2 currentCallback;

    // Campos para flujo EMV IC
    private Promise currentIcPromise;
    private String lastIcAtr;
    private int lastIcCardType;
    private String lastIcPan;

    public SunmiCardModule(ReactApplicationContext context) {
        super(context);
        this.reactContext = context;
    }

    @NonNull
    @Override
    public String getName() {
        return "SunmiCardModule";
    }

    /**
     * Inicializa el SDK Sunmi Pay y obtiene ReadCardOptV2.
     */
    @ReactMethod
    public void initialize(Promise promise) {
        SunmiCardManager.getInstance().init(reactContext, new SunmiCardManager.ConnectCallback() {
            @Override
            public void onConnected() {
                readCardOptV2 = SunmiCardManager.getInstance().getReadCardOptV2();
                emvOptV2 = SunmiCardManager.getInstance().getEmvOptV2();

                // Inicializar EMV (llaves + AIDs/CAPKs + terminal) igual que el demo
                Log.i(TAG, "initialize: SDK conectado, inicializando EMV...");
                EmvConfigHelper.initEmvIfNeeded();

                if (readCardOptV2 != null) {
                    Log.i(TAG, "initialize: readCardOptV2 listo");
                    promise.resolve(true);
                } else {
                    Log.e(TAG, "initialize: ReadCardOptV2 es null después de conectar el SDK");
                    promise.reject("NO_READCARD", "ReadCardOptV2 is null después de conectar el SDK");
                }
            }

            @Override
            public void onError(String message) {
                Log.e(TAG, "initialize: error al conectar SDK: " + message);
                promise.reject("INIT_ERROR", message);
            }
        });
    }

    private boolean ensureReady(Promise promise) {
        if (readCardOptV2 == null) {
            promise.reject("NOT_INITIALIZED", "Debes llamar primero a initialize()");
            return false;
        }
        return true;
    }

    /**
     * Lee una tarjeta de banda magnética y devuelve el PAN extraído del track2.
     */
    @ReactMethod
    public void readMagCard(Promise promise) {
        if (!ensureReady(promise)) return;
        try {
            currentCallback = new CheckCardCallbackV2Wrapper() {
                @Override
                public void findMagCard(Bundle info) throws RemoteException {
                    try {
                        readCardOptV2.cancelCheckCard();
                    } catch (Exception ignored) {
                    }

                    String track2 = info.getString("TRACK2");
                    String pan = parsePanFromTrack2(track2);

                    Log.i(TAG, "readMagCard: TRACK2=" + track2 + " PAN=" + pan);

                    WritableMap result = Arguments.createMap();
                    result.putString("type", "MAG");
                    result.putString("pan", pan);
                    result.putString("track2", track2);
                    promise.resolve(result);
                }

                @Override
                public void onError(int code, String message) throws RemoteException {
                    try {
                        readCardOptV2.cancelCheckCard();
                    } catch (Exception ignored) {
                    }
                    Log.e(TAG, "readMagCard onError: code=" + code + " msg=" + message);
                    promise.reject("MAG_ERROR", message + " (" + code + ")");
                }
            };

            Log.i(TAG, "readMagCard: llamando checkCard MAG...");
            readCardOptV2.checkCard(
                    AidlConstantsV2.CardType.MAGNETIC.getValue(),
                    currentCallback,
                    60
            );
        } catch (Exception e) {
            Log.e(TAG, "readMagCard exception", e);
            promise.reject("MAG_EXCEPTION", e);
        }
    }

    /**
     * Lee una tarjeta IC (chip) usando flujo EMV simplificado para obtener el PAN.
     */
    @ReactMethod
    public void readICCard(Promise promise) {
        if (!ensureReady(promise)) return;

        if (currentIcPromise != null) {
            Log.w(TAG, "readICCard: ya hay una lectura IC/EMV en curso");
            promise.reject("IC_BUSY", "Ya hay una lectura IC/EMV en curso");
            return;
        }

        if (emvOptV2 == null) {
            emvOptV2 = SunmiCardManager.getInstance().getEmvOptV2();
        }
        if (emvOptV2 == null) {
            Log.e(TAG, "readICCard: EMVOptV2 es null; EMV no disponible");
            promise.reject("NO_EMV", "EMVOptV2 es null; el SDK EMV no está disponible");
            return;
        }

        currentIcPromise = promise;
        lastIcAtr = null;
        lastIcCardType = 0;
        lastIcPan = null;

        try {
            currentCallback = new CheckCardCallbackV2Wrapper() {
                @Override
                public void findICCardEx(Bundle info) throws RemoteException {
                    try {
                        readCardOptV2.cancelCheckCard();
                    } catch (Exception ignored) {
                    }

                    lastIcAtr = info.getString("atr");
                    lastIcCardType = info.getInt("cardType", AidlConstantsV2.CardType.IC.getValue());
                    Log.i(TAG, "findICCardEx: atr=" + lastIcAtr + " cardType=" + lastIcCardType);

                    startIcEmvProcess();
                }

                @Override
                public void onErrorEx(Bundle info) throws RemoteException {
                    try {
                        readCardOptV2.cancelCheckCard();
                    } catch (Exception ignored) {
                    }

                    if (currentIcPromise != null) {
                        int code = info.getInt("code");
                        String msg = info.getString("message");
                        Log.e(TAG, "readICCard onErrorEx: code=" + code + " msg=" + msg);
                        currentIcPromise.reject("IC_ERROR", msg + " (" + code + ")");
                        currentIcPromise = null;
                    }
                }
            };

            Log.i(TAG, "readICCard: llamando checkCard IC...");
            readCardOptV2.checkCard(
                    AidlConstantsV2.CardType.IC.getValue(),
                    currentCallback,
                    60
            );
        } catch (Exception e) {
            Log.e(TAG, "readICCard exception", e);
            if (currentIcPromise != null) {
                currentIcPromise.reject("IC_EXCEPTION", e);
                currentIcPromise = null;
            }
        }
    }

    /**
     * Inicia un flujo EMV simplificado para tarjetas IC con el objetivo de obtener el PAN.
     */
    private void startIcEmvProcess() {
        if (emvOptV2 == null) {
            emvOptV2 = SunmiCardManager.getInstance().getEmvOptV2();
        }
        if (emvOptV2 == null) {
            Log.e(TAG, "startIcEmvProcess: EMVOptV2 es null");
            if (currentIcPromise != null) {
                currentIcPromise.reject("NO_EMV", "EMVOptV2 es null al iniciar EMV");
                currentIcPromise = null;
            }
            return;
        }
        try {
            Log.i(TAG, "startIcEmvProcess: initEmvProcess()");
            emvOptV2.initEmvProcess();

            Bundle bundle = new Bundle();
            bundle.putString("amount", "000000000001");
            bundle.putString("transType", "00"); // Compra
            bundle.putInt("flowType", AidlConstantsV2.EMV.FlowType.TYPE_EMV_STANDARD);
            bundle.putInt("cardType", AidlConstantsV2.CardType.IC.getValue());

            Log.i(TAG, "startIcEmvProcess: llamando transactProcessEx()");
            emvOptV2.transactProcessEx(bundle, mICEMVListener);
        } catch (Exception e) {
            Log.e(TAG, "startIcEmvProcess: error al iniciar EMV", e);
            if (currentIcPromise != null) {
                currentIcPromise.reject("EMV_START_ERROR", e);
                currentIcPromise = null;
            }
        }
    }

    /**
     * Listener EMV simplificado para flujo IC:
     * - Auto-elige AID.
     * - Auto-confirma PAN.
     * - Omite PIN/firma.
     * - Simula online OK.
     */
    private final EMVListenerV2 mICEMVListener = new EMVListenerV2.Stub() {

        @Override
        public void onWaitAppSelect(java.util.List<EMVCandidateV2> appNameList, boolean isFirstSelect) throws RemoteException {
            int size = (appNameList == null) ? 0 : appNameList.size();
            Log.i(TAG, "EMV onWaitAppSelect: size=" + size + " isFirstSelect=" + isFirstSelect);
            if (emvOptV2 != null) {
                emvOptV2.importAppSelect(0);
            }
        }

        @Override
        public void onAppFinalSelect(String tag9F06Value) throws RemoteException {
            Log.i(TAG, "EMV onAppFinalSelect: AID=" + tag9F06Value);
            if (emvOptV2 != null) {
                emvOptV2.importAppFinalSelectStatus(0);
            }
        }

        @Override
        public void onConfirmCardNo(String cardNo) throws RemoteException {
            Log.i(TAG, "EMV onConfirmCardNo: cardNo=" + cardNo);
            lastIcPan = cardNo;
            if (emvOptV2 != null) {
                emvOptV2.importCardNoStatus(0);
            }
        }

        @Override
        public void onRequestShowPinPad(int pinType, int remainTime) throws RemoteException {
            Log.i(TAG, "EMV onRequestShowPinPad: pinType=" + pinType + " remainTime=" + remainTime + " (se omite PIN)");
            if (emvOptV2 != null) {
                emvOptV2.importPinInputStatus(pinType, 2); // 2 = PIN skipped
            }
        }

        @Override
        public void onRequestSignature() throws RemoteException {
            Log.i(TAG, "EMV onRequestSignature: se acepta sin capturar firma");
            if (emvOptV2 != null) {
                emvOptV2.importSignatureStatus(0);
            }
        }

        @Override
        public void onCertVerify(int certType, String certInfo) throws RemoteException {
            Log.i(TAG, "EMV onCertVerify: certType=" + certType + " certInfo=" + certInfo);
            if (emvOptV2 != null) {
                emvOptV2.importCertStatus(0);
            }
        }

        @Override
        public void onOnlineProc() throws RemoteException {
            Log.i(TAG, "EMV onOnlineProc: simulando online aprobado");
            if (emvOptV2 != null) {
                String[] tags = new String[0];
                String[] values = new String[0];
                byte[] out = new byte[256];
                emvOptV2.importOnlineProcStatus(0, tags, values, out);
            }
        }

        @Override
        public void onCardDataExchangeComplete() throws RemoteException {
            Log.i(TAG, "EMV onCardDataExchangeComplete");
        }

        @Override
        public void onTransResult(int code, String desc) throws RemoteException {
            Log.i(TAG, "EMV onTransResult: code=" + code + " desc=" + desc + " lastIcPan=" + lastIcPan);
            if (currentIcPromise == null) {
                Log.w(TAG, "EMV onTransResult: currentIcPromise es null");
                return;
            }

            try {
                // 1) Intentar obtener datos seguros de cuenta (SRED): PAN enmascarado + PAN/Track2 cifrados
                AccountSecResult sec = tryGetAccountSecData();

                // PAN enmascarado preferente: viene de SRED (panMask) o, en su defecto,
                // del cardNo que entrega onConfirmCardNo (que también puede venir enmascarado).
                String panMasked = "";
                if (sec != null && sec.panMasked != null) {
                    panMasked = sec.panMasked;
                } else if (lastIcPan != null) {
                    panMasked = lastIcPan;
                }

                // 2) PAN "claro" sólo se intentará obtener cuando SRED esté desactivado.
                //    Si SRED está ON, getTlv(5A/57) no devolverá datos sensibles.
                String panPlain = "";
                if (sec == null || (sec.panEnc5A == null && sec.track2Enc57 == null)) {
                    Log.i(TAG, "EMV onTransResult: sin datos cifrados (probable SRED OFF), intentando TLVs 57/5A...");
                    String fromTlv = tryGetEmvPan();
                    if (fromTlv != null && !fromTlv.isEmpty()) {
                        panPlain = fromTlv;
                    }
                }

                Log.i(TAG, "EMV onTransResult: panMasked=" + panMasked
                        + " panPlain=" + panPlain
                        + " panEnc5A=" + (sec != null ? sec.panEnc5A : "null")
                        + " track2Enc57=" + (sec != null ? sec.track2Enc57 : "null"));

                WritableMap result = Arguments.createMap();
                result.putString("type", "IC");
                // Campo histórico: PAN "claro" (puede venir vacío si SRED está activo)
                result.putString("pan", panPlain != null ? panPlain : "");
                // Nuevos campos seguros:
                result.putString("panMasked", panMasked != null ? panMasked : "");
                result.putString("panEnc5A", sec != null && sec.panEnc5A != null ? sec.panEnc5A : "");
                result.putString("track2Enc57", sec != null && sec.track2Enc57 != null ? sec.track2Enc57 : "");

                result.putString("atr", lastIcAtr != null ? lastIcAtr : "");
                result.putInt("cardType", lastIcCardType != 0 ? lastIcCardType : AidlConstantsV2.CardType.IC.getValue());
                result.putInt("emvResultCode", code);
                result.putString("emvResultDesc", desc);

                currentIcPromise.resolve(result);
            } catch (Exception e) {
                Log.e(TAG, "EMV onTransResult: excepción al construir resultado", e);
                currentIcPromise.reject("EMV_RESULT_ERROR", e);
            } finally {
                currentIcPromise = null;
            }
        }

        @Override
        public void onConfirmationCodeVerified() throws RemoteException {
            Log.i(TAG, "EMV onConfirmationCodeVerified");
        }

        @Override
        public void onRequestDataExchange(String cardNo) throws RemoteException {
            Log.i(TAG, "EMV onRequestDataExchange: cardNo=" + cardNo);
            if (emvOptV2 != null) {
                emvOptV2.importDataExchangeStatus(0);
            }
        }

        @Override
        public void onTermRiskManagement() throws RemoteException {
            Log.i(TAG, "EMV onTermRiskManagement");
            if (emvOptV2 != null) {
                emvOptV2.importTermRiskManagementStatus(0);
            }
        }

        @Override
        public void onPreFirstGenAC() throws RemoteException {
            Log.i(TAG, "EMV onPreFirstGenAC");
            if (emvOptV2 != null) {
                emvOptV2.importPreFirstGenACStatus(0);
            }
        }

        @Override
        public void onDataStorageProc(String[] containerID, String[] containerContent) throws RemoteException {
            Log.i(TAG, "EMV onDataStorageProc");
            if (emvOptV2 != null) {
                String[] tags = new String[0];
                String[] values = new String[0];
                emvOptV2.importDataStorage(tags, values);
            }
        }
    };

    /**
     * Lee una tarjeta NFC (contactless). Devuelve UUID/ATS/SAK básicos.
     */
    @ReactMethod
    public void readNFCCard(Promise promise) {
        if (!ensureReady(promise)) return;
        try {
            currentCallback = new CheckCardCallbackV2Wrapper() {
                @Override
                public void findRFCardEx(Bundle info) throws RemoteException {
                    try {
                        readCardOptV2.cancelCheckCard();
                    } catch (Exception ignored) {
                    }

                    WritableMap result = Arguments.createMap();
                    result.putString("type", "NFC");
                    result.putString("uuid", info.getString("uuid"));
                    result.putString("ats", info.getString("ats"));
                    result.putInt("cardType", info.getInt("cardType"));
                    promise.resolve(result);
                }

                @Override
                public void onErrorEx(Bundle info) throws RemoteException {
                    try {
                        readCardOptV2.cancelCheckCard();
                    } catch (Exception ignored) {
                    }
                    int code = info.getInt("code");
                    String msg = info.getString("message");
                    promise.reject("NFC_ERROR", msg + " (" + code + ")");
                }
            };

            int types = AidlConstantsV2.CardType.NFC.getValue();
            readCardOptV2.checkCard(
                    types,
                    currentCallback,
                    60
            );
        } catch (Exception e) {
            promise.reject("NFC_EXCEPTION", e);
        }
    }

    /**
     * Cancela cualquier operación de lectura en curso.
     */
    @ReactMethod
    public void stopRead(Promise promise) {
        if (readCardOptV2 == null) {
            promise.resolve(null);
            return;
        }
        try {
            readCardOptV2.cancelCheckCard();
            promise.resolve(true);
        } catch (Exception e) {
            promise.reject("STOP_ERROR", e);
        }
    }

    private String parsePanFromTrack2(String track2) {
        if (track2 == null) return "";
        int idx = track2.indexOf('=');
        if (idx > 0) {
            return track2.substring(0, idx);
        }
        return track2;
    }

    /**
     * Intenta leer el PAN desde el kernel EMV usando los tags 57 (Track2) o 5A (PAN).
     */
    private String tryGetEmvPan() {
        if (emvOptV2 == null) {
            emvOptV2 = SunmiCardManager.getInstance().getEmvOptV2();
        }
        if (emvOptV2 == null) {
            Log.e(TAG, "tryGetEmvPan: emvOptV2 es null");
            return "";
        }
        try {
            byte[] out = new byte[64];

            int len = emvOptV2.getTlv(AidlConstantsV2.EMV.TLVOpCode.OP_NORMAL, "57", out);
            if (len > 0) {
                String panFrom57 = parsePanFromTrack2Bcd(out, len);
                Log.i(TAG, "tryGetEmvPan: TLV 57 len=" + len + " pan=" + panFrom57);
                if (panFrom57 != null && !panFrom57.isEmpty()) {
                    return panFrom57;
                }
            } else {
                Log.i(TAG, "tryGetEmvPan: TLV 57 no disponible, len=" + len);
            }

            len = emvOptV2.getTlv(AidlConstantsV2.EMV.TLVOpCode.OP_NORMAL, "5A", out);
            if (len > 0) {
                String panFrom5A = parsePanFromTag5ABcd(out, len);
                Log.i(TAG, "tryGetEmvPan: TLV 5A len=" + len + " pan=" + panFrom5A);
                if (panFrom5A != null && !panFrom5A.isEmpty()) {
                    return panFrom5A;
                }
            } else {
                Log.i(TAG, "tryGetEmvPan: TLV 5A no disponible, len=" + len);
            }
        } catch (Exception e) {
            Log.e(TAG, "tryGetEmvPan: excepción leyendo TLVs 57/5A", e);
        }
        return "";
    }

    /**
     * Decodifica un valor BCD de Track2 (tag 57) y extrae el PAN.
     */
    private String parsePanFromTrack2Bcd(byte[] data, int len) {
        if (data == null || len <= 0) return "";
        String digits = bcdToDigitString(data, len);
        if (digits.isEmpty()) return "";

        StringBuilder filtered = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            char c = digits.charAt(i);
            if ((c >= '0' && c <= '9') || c == '=' || c == 'D') {
                filtered.append(c);
            }
        }
        String track2 = filtered.toString();
        int idx = track2.indexOf('=');
        if (idx < 0) {
            idx = track2.indexOf('D');
        }
        if (idx > 0) {
            String pan = track2.substring(0, idx);
            Log.i(TAG, "parsePanFromTrack2Bcd: track2=" + track2 + " pan=" + pan);
            return pan;
        }
        Log.i(TAG, "parsePanFromTrack2Bcd: track2 sin separador: " + track2);
        return "";
    }

    /**
     * Decodifica un valor BCD de PAN (tag 5A). Los nibbles 'F' al final son padding.
     */
    private String parsePanFromTag5ABcd(byte[] data, int len) {
        if (data == null || len <= 0) return "";
        String digits = bcdToDigitString(data, len);
        if (digits.isEmpty()) return "";
        StringBuilder pan = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            char c = digits.charAt(i);
            if (c == 'F') {
                break;
            }
            if (c >= '0' && c <= '9') {
                pan.append(c);
            }
        }
        String panStr = pan.toString();
        Log.i(TAG, "parsePanFromTag5ABcd: digits=" + digits + " pan=" + panStr);
        return panStr;
    }

    /**
     * Convierte bytes en BCD a una cadena de caracteres (0-9, D, =, F).
     */
    private String bcdToDigitString(byte[] data, int len) {
        StringBuilder sb = new StringBuilder(len * 2);
        for (int i = 0; i < len; i++) {
            int v = data[i] & 0xFF;
            int high = (v >>> 4) & 0x0F;
            int low = v & 0x0F;
            sb.append(nibbleToChar(high));
            sb.append(nibbleToChar(low));
        }
        return sb.toString();
    }

    /**
     * Mapea un nibble BCD (0x0–0xF) a un carácter.
     */
    private char nibbleToChar(int nibble) {
        if (nibble >= 0 && nibble <= 9) {
            return (char) ('0' + nibble);
        }
        if (nibble == 0x0D) {
            return 'D';
        }
        if (nibble == 0x0E) {
            return '=';
        }
        return 'F';
    }

    /**
     * Contenedor simple para los datos de cuenta protegidos por SRED.
     */
    private static class AccountSecResult {
        final String panMasked;
        final String panEnc5A;
        final String track2Enc57;

        AccountSecResult(String panMasked, String panEnc5A, String track2Enc57) {
            this.panMasked = panMasked;
            this.panEnc5A = panEnc5A;
            this.track2Enc57 = track2Enc57;
        }
    }

    /**
     * Intenta leer los datos de cuenta protegidos desde el kernel EMV usando
     * EMVOptV2.getAccountSecData(), como recomienda la documentación de Sunmi:
     *
     *  - panMask: PAN enmascarado (seguro para UI/logs).
     *  - 5AEnc: PAN cifrado (tag 5A).
     *  - 57Enc: Track2 cifrado (tag 57).
     *
     * Requiere que se haya llamado antes a EMVOptV2.setAccountDataSecParam().
     */
    private AccountSecResult tryGetAccountSecData() {
        if (emvOptV2 == null) {
            emvOptV2 = SunmiCardManager.getInstance().getEmvOptV2();
        }
        if (emvOptV2 == null) {
            Log.e(TAG, "tryGetAccountSecData: emvOptV2 es null");
            return null;
        }
        try {
            String[] tags = new String[]{"5A", "57"};
            Bundle out = new Bundle();
            int r = emvOptV2.getAccountSecData(
                    AidlConstantsV2.EMV.TLVOpCode.OP_NORMAL,
                    tags,
                    out
            );
            Log.i(TAG, "tryGetAccountSecData: getAccountSecData result=" + r);
            if (r < 0) {
                return null;
            }

            String panMask = out.getString("panMask");
            String enc5A = out.getString("5AEnc");
            String enc57 = out.getString("57Enc");

            Log.i(TAG, "tryGetAccountSecData: panMask=" + panMask
                    + " 5AEnc=" + enc5A
                    + " 57Enc=" + enc57);

            if (panMask == null && enc5A == null && enc57 == null) {
                return null;
            }
            return new AccountSecResult(panMask, enc5A, enc57);
        } catch (Exception e) {
            Log.e(TAG, "tryGetAccountSecData: excepción en getAccountSecData", e);
            return null;
        }
    }
}