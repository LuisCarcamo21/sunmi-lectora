package com.sunmip3rn.sunmi;

import android.util.Log;

import com.sunmi.pay.hardware.aidlv2.AidlConstantsV2;
import com.sunmi.pay.hardware.aidlv2.bean.AidV2;
import com.sunmi.pay.hardware.aidlv2.bean.CapkV2;
import com.sunmi.pay.hardware.aidlv2.bean.EmvTermParamV2;
import com.sunmi.pay.hardware.aidlv2.emv.EMVOptV2;
import com.sunmi.pay.hardware.aidlv2.security.SecurityOptV2;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

public final class EmvConfigHelper {

    private static final String TAG = "SunmiP3RN-EMV";
    private static boolean initialized = false;

    private EmvConfigHelper() {
    }

    public static synchronized void initEmvIfNeeded() {
        if (initialized) {
            return;
        }

        SecurityOptV2 securityOptV2 = SunmiCardManager.getInstance().getSecurityOptV2();
        EMVOptV2 emvOptV2 = SunmiCardManager.getInstance().getEmvOptV2();

        if (securityOptV2 == null || emvOptV2 == null) {
            Log.e(TAG, "initEmvIfNeeded: SecurityOptV2 o EMVOptV2 son null; no se puede inicializar EMV");
            return;
        }

        try {
            Map<String, String> config = getConfigChina();
            initKey(securityOptV2);
            initAidAndRid(emvOptV2);
            setTerminalParam(emvOptV2, config);
            // Configurar parámetros de seguridad de datos de cuenta (SRED):
            // - PAN/Track2 cifrados usando la TDK (índice 14)
            // - PAN enmascarado según encMaskStart/encMaskEnd
            configureAccountSecParam(emvOptV2);
            initialized = true;
            Log.i(TAG, "initEmvIfNeeded: EMV inicializado");
        } catch (Exception e) {
            Log.e(TAG, "initEmvIfNeeded: error inicializando EMV", e);
        }
    }

    private static Map<String, String> getConfigChina() {
        Map<String, String> map = new HashMap<>();
        map.put("countryCode", "0340");
        map.put("capability", "E0F8C8");
        map.put("5F2A", "0340");
        map.put("5F36", "02");
        return map;
    }

    private static void initKey(SecurityOptV2 securityOptV2) {
        try {
            byte[] cvByte = hexStr2Bytes("82E13665B4624DF5");

            byte[] dataByte = hexStr2Bytes("11111111111111111111111111111111");
            int result = securityOptV2.savePlaintextKey(
                    AidlConstantsV2.Security.KEY_TYPE_KEK,
                    dataByte,
                    cvByte,
                    AidlConstantsV2.Security.KEY_ALG_TYPE_3DES,
                    10
            );
            Log.i(TAG, "save KEK result: " + result);
            if (result != 0) {
                Log.e(TAG, "save KEK fail");
                return;
            }

            dataByte = hexStr2Bytes("F40379AB9E0EC533F40379AB9E0EC533");
            result = securityOptV2.saveCiphertextKey(
                    AidlConstantsV2.Security.KEY_TYPE_TMK,
                    dataByte,
                    cvByte,
                    10,
                    AidlConstantsV2.Security.KEY_ALG_TYPE_3DES,
                    11
            );
            Log.i(TAG, "save TMK result: " + result);
            if (result != 0) {
                Log.e(TAG, "save TMK fail");
                return;
            }

            result = securityOptV2.saveCiphertextKey(
                    AidlConstantsV2.Security.KEY_TYPE_PIK,
                    dataByte,
                    cvByte,
                    11,
                    AidlConstantsV2.Security.KEY_ALG_TYPE_3DES,
                    12
            );
            Log.i(TAG, "save PIK result: " + result);
            if (result != 0) {
                Log.e(TAG, "save PIK fail");
                return;
            }

            result = securityOptV2.saveCiphertextKey(
                    AidlConstantsV2.Security.KEY_TYPE_MAK,
                    dataByte,
                    cvByte,
                    11,
                    AidlConstantsV2.Security.KEY_ALG_TYPE_3DES,
                    13
            );
            Log.i(TAG, "save MAK result: " + result);
            if (result != 0) {
                Log.e(TAG, "save MAK fail");
                return;
            }

            result = securityOptV2.saveCiphertextKey(
                    AidlConstantsV2.Security.KEY_TYPE_TDK,
                    dataByte,
                    cvByte,
                    11,
                    AidlConstantsV2.Security.KEY_ALG_TYPE_3DES,
                    14
            );
            Log.i(TAG, "save TDK result: " + result);
            if (result != 0) {
                Log.e(TAG, "save TDK fail");
            } else {
                Log.i(TAG, "initKey success");
            }
        } catch (Exception e) {
            Log.e(TAG, "initKey fail", e);
        }
    }

    /**
     * Inicializa AIDs/CAPKs.
     *
     * Basado en los logs:
     *  - EMV onTransResult: code=-4106 desc="Trans terminado (Terminal no tienen app)"
     * eso indica que, tras borrar/reescribir los AIDs, el kernel no encuentra
     * ninguna aplicación compatible (AID) en la tarjeta.
     *
     * Muchos terminales Sunmi ya traen los AIDs/CAPKs correctos de fábrica.
     * Para no romper esa configuración, aquí ya NO borramos ni añadimos AIDs/CAPKs
     * y dejamos los que vienen preinstalados en el dispositivo.
     */
    private static void initAidAndRid(EMVOptV2 emvOptV2) {
        try {
            // No tocar AIDs/CAPKs de fábrica:
            // emvOptV2.deleteAid(null);
            // emvOptV2.deleteCapk(null, null);
            Log.i(TAG, "initAidAndRid: se mantienen los AIDs/CAPKs de fábrica del terminal");
        } catch (Exception e) {
            Log.e(TAG, "initAidAndRid fail", e);
        }
    }

    private static void setTerminalParam(EMVOptV2 emvOptV2, Map<String, String> map) {
        try {
            EmvTermParamV2 emvTermParam = new EmvTermParamV2();
            // País y moneda del terminal (por defecto China, debe adaptarse a tu país/banco).
            emvTermParam.countryCode = map.get("countryCode");
            emvTermParam.capability = map.get("capability");
            int result = emvOptV2.setTerminalParam(emvTermParam);
            Log.i(TAG, "setTerminalParam result: " + result);
        } catch (Exception e) {
            Log.e(TAG, "setTerminalParam fail", e);
        }
    }

    /**
     * Configura la política de seguridad de datos de cuenta (SRED) para EMV.
     *
     * Usa setAccountDataSecParam() tal como describe la documentación de Sunmi:
     *   - encKeySystem: sistema de claves (SEC_MKSK)
     *   - encKeyIndex: índice de TDK (aquí reutilizamos el 14 que se carga en initKey())
     *   - encMode: modo de cifrado (CBC)
     *   - encIv: IV (vector de inicialización)
     *   - encMaskStart / encMaskEnd / encMaskWord: enmascarado del PAN
     *   - sred: true para habilitar SRED (no devuelve PAN claro en TLVs, sólo datos seguros)
     */
    private static void configureAccountSecParam(EMVOptV2 emvOptV2) {
        try {
            android.os.Bundle bundle = new android.os.Bundle();
            // Sistema de claves: MK/SK
            bundle.putInt("encKeySystem", AidlConstantsV2.Security.SEC_MKSK);
            // Índice de la TDK que configuramos en initKey() (KEY_TYPE_TDK con index 14)
            bundle.putInt("encKeyIndex", 14);
            // Modo de cifrado
            bundle.putInt("encMode", AidlConstantsV2.Security.DATA_MODE_CBC);
            // IV de 16 bytes en cero (ejemplo); el banco puede requerir otro valor.
            bundle.putByteArray("encIv", new byte[16]);
            // Cómo se enmascara el PAN (por ejemplo, mostrar 6 primeros y 4 últimos dígitos)
            bundle.putInt("encMaskStart", 6);
            bundle.putInt("encMaskEnd", 4);
            bundle.putChar("encMaskWord", '*');
            // IMPORTANTE:
            // Por ahora NO activamos SRED a nivel de SDK de pago porque en algunos
            // firmwares hace que checkCard() devuelva -30001 directamente.
            // Dejamos sred en false; más adelante, cuando el adquirente/Sunmi
            // proporcionen el perfil definitivo, se puede cambiar a true.
            bundle.putBoolean("sred", false);

            int code = emvOptV2.setAccountDataSecParam(bundle);
            Log.i(TAG, "configureAccountSecParam / setAccountDataSecParam result: " + code);
        } catch (Exception e) {
            Log.e(TAG, "configureAccountSecParam fail", e);
        }
    }

    private static byte[] hexStr2Bytes(String hex) {
        if (hex == null) return new byte[0];
        int len = hex.length();
        if (len % 2 != 0) {
            hex = "0" + hex;
            len = hex.length();
        }
        byte[] out = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            int hi = Character.digit(hex.charAt(i), 16);
            int lo = Character.digit(hex.charAt(i + 1), 16);
            if (hi < 0 || lo < 0) {
                hi = 0;
                lo = 0;
            }
            out[i / 2] = (byte) ((hi << 4) | lo);
        }
        return out;
    }

    private static byte hexStr2Byte(String hex) {
        byte[] b = hexStr2Bytes(hex);
        return b.length > 0 ? b[0] : 0;
    }

    private static AidV2 hexStr2Aid(String hexStr) {
        byte[] data = hexStr2Bytes(hexStr);
        Map<String, Tlv> map = buildTlvMap(data);
        AidV2 aidV2 = new AidV2();

        Tlv tlv;

        tlv = map.get("DF21");
        if (tlv != null) aidV2.cvmLmt = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("DF20");
        if (tlv != null) aidV2.termClssLmt = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("DF19");
        if (tlv != null) aidV2.termClssOfflineFloorLmt = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("9F7B");
        if (tlv != null) aidV2.termOfflineFloorLmt = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("9F06");
        if (tlv != null) aidV2.aid = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("DF01");
        if (tlv != null) aidV2.selFlag = hexStr2Byte(tlv.valueHex);
        tlv = map.get("DF17");
        if (tlv != null) aidV2.targetPer = hexStr2Byte(tlv.valueHex);
        tlv = map.get("DF16");
        if (tlv != null) aidV2.maxTargetPer = hexStr2Byte(tlv.valueHex);
        tlv = map.get("9F1B");
        if (tlv != null) aidV2.floorLimit = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("DF15");
        if (tlv != null) aidV2.threshold = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("DF13");
        if (tlv != null) aidV2.TACDenial = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("DF12");
        if (tlv != null) aidV2.TACOnline = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("DF11");
        if (tlv != null) aidV2.TACDefault = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("9F01");
        if (tlv != null) aidV2.AcquierId = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("DF14");
        if (tlv != null) aidV2.dDOL = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("9F09");
        if (tlv != null) aidV2.version = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("9F4E");
        if (tlv != null) aidV2.merchName = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("9F15");
        if (tlv != null) aidV2.merchCateCode = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("9F16");
        if (tlv != null) aidV2.merchId = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("9F3C");
        if (tlv != null) aidV2.referCurrCode = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("9F3D");
        if (tlv != null) aidV2.referCurrExp = hexStr2Byte(tlv.valueHex);
        tlv = map.get("DFC108");
        if (tlv != null) aidV2.clsStatusCheck = hexStr2Byte(tlv.valueHex);
        tlv = map.get("DFC109");
        if (tlv != null) aidV2.zeroCheck = hexStr2Byte(tlv.valueHex);
        tlv = map.get("DFC10A");
        if (tlv != null) aidV2.kernelType = hexStr2Byte(tlv.valueHex);
        tlv = map.get("DFC10B");
        if (tlv != null) aidV2.paramType = hexStr2Byte(tlv.valueHex);
        tlv = map.get("9F66");
        if (tlv != null) aidV2.ttq = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("9F1C");
        if (tlv != null) aidV2.termId = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("9F1D");
        if (tlv != null) aidV2.riskManData = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("DF8101");
        if (tlv != null) aidV2.referCurrCon = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("DF8102");
        if (tlv != null) aidV2.tDOL = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("DFC10C");
        if (tlv != null) aidV2.kernelID = hexStr2Bytes(tlv.valueHex);

        return aidV2;
    }

    private static CapkV2 hexStr2Rid(String hexStr) {
        byte[] data = hexStr2Bytes(hexStr);
        Map<String, Tlv> map = buildTlvMap(data);
        CapkV2 capkV2 = new CapkV2();

        Tlv tlv;

        tlv = map.get("9F06");
        if (tlv != null) capkV2.rid = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("9F22");
        if (tlv != null) capkV2.index = hexStr2Byte(tlv.valueHex);
        tlv = map.get("DF06");
        if (tlv != null) capkV2.hashInd = hexStr2Byte(tlv.valueHex);
        tlv = map.get("DF07");
        if (tlv != null) capkV2.arithInd = hexStr2Byte(tlv.valueHex);
        tlv = map.get("DF02");
        if (tlv != null) capkV2.modul = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("DF04");
        if (tlv != null) capkV2.exponent = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("DF05");
        if (tlv != null) capkV2.expDate = hexStr2Bytes(tlv.valueHex);
        tlv = map.get("DF03");
        if (tlv != null) capkV2.checkSum = hexStr2Bytes(tlv.valueHex);

        return capkV2;
    }

    private static Map<String, Tlv> buildTlvMap(byte[] data) {
        Map<String, Tlv> map = new HashMap<>();
        int i = 0;
        while (i < data.length) {
            int tagStart = i;
            if (i >= data.length) break;
            int first = data[i++] & 0xFF;
            byte[] tagBytes;
            if ((first & 0x1F) == 0x1F) {
                int j = i;
                while (j < data.length) {
                    int b = data[j++] & 0xFF;
                    if ((b & 0x80) == 0) break;
                }
                int tagLen = j - tagStart;
                tagBytes = Arrays.copyOfRange(data, tagStart, tagStart + tagLen);
                i = tagStart + tagLen;
            } else {
                tagBytes = new byte[]{(byte) first};
            }

            if (i >= data.length) break;
            int lenByte = data[i++] & 0xFF;
            int len;
            if ((lenByte & 0x80) != 0) {
                int numLenBytes = lenByte & 0x7F;
                len = 0;
                for (int k = 0; k < numLenBytes && i < data.length; k++) {
                    len = (len << 8) | (data[i++] & 0xFF);
                }
            } else {
                len = lenByte;
            }
            if (len < 0 || i + len > data.length) {
                break;
            }
            byte[] value = Arrays.copyOfRange(data, i, i + len);
            i += len;

            String tagHex = bytesToHex(tagBytes);
            String valueHex = bytesToHex(value);
            Tlv tlv = new Tlv(tagHex, valueHex);
            map.put(tagHex, tlv);
        }
        return map;
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02X", b & 0xFF));
        }
        return sb.toString();
    }

    private static final class Tlv {
        final String tagHex;
        final String valueHex;

        Tlv(String tagHex, String valueHex) {
            this.tagHex = tagHex;
            this.valueHex = valueHex;
        }
    }
}