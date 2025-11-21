package com.sunmip3rn.sunmi;

import android.content.Context;

import com.sunmi.pay.hardware.aidlv2.emv.EMVOptV2;
import com.sunmi.pay.hardware.aidlv2.readcard.ReadCardOptV2;
import com.sunmi.pay.hardware.aidlv2.security.SecurityOptV2;
import com.sunmi.pay.hardware.aidlv2.system.BasicOptV2;

import sunmi.paylib.SunmiPayKernel;

public class SunmiCardManager {

    private static SunmiCardManager instance;

    private ReadCardOptV2 readCardOptV2;
    private EMVOptV2 emvOptV2;
    private BasicOptV2 basicOptV2;
    private SecurityOptV2 securityOptV2;
    private boolean connected = false;

    public interface ConnectCallback {
        void onConnected();
        void onError(String message);
    }

    private SunmiCardManager() {
    }

    public static synchronized SunmiCardManager getInstance() {
        if (instance == null) {
            instance = new SunmiCardManager();
        }
        return instance;
    }

    public boolean isConnected() {
        return connected && readCardOptV2 != null;
    }

    public void init(Context context, ConnectCallback callback) {
        if (isConnected()) {
            if (callback != null) {
                callback.onConnected();
            }
            return;
        }

        SunmiPayKernel kernel = SunmiPayKernel.getInstance();
        kernel.initPaySDK(context.getApplicationContext(), new SunmiPayKernel.ConnectCallback() {
            @Override
            public void onConnectPaySDK() {
                readCardOptV2 = kernel.mReadCardOptV2;
                emvOptV2 = kernel.mEMVOptV2;
                basicOptV2 = kernel.mBasicOptV2;
                securityOptV2 = kernel.mSecurityOptV2;
                connected = true;
                if (callback != null) {
                    callback.onConnected();
                }
            }

            @Override
            public void onDisconnectPaySDK() {
                connected = false;
                readCardOptV2 = null;
                emvOptV2 = null;
                basicOptV2 = null;
                securityOptV2 = null;
                if (callback != null) {
                    callback.onError("Sunmi Pay SDK disconnected");
                }
            }
        });
    }

    public ReadCardOptV2 getReadCardOptV2() {
        return readCardOptV2;
    }

    public EMVOptV2 getEmvOptV2() {
        return emvOptV2;
    }

    public BasicOptV2 getBasicOptV2() {
        return basicOptV2;
    }

    public SecurityOptV2 getSecurityOptV2() {
        return securityOptV2;
    }
}