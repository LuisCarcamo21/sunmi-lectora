package com.sm.sdk.demo.wrapper;

import android.os.Bundle;
import android.os.RemoteException;

import com.sunmi.pay.hardware.aidlv2.readcard.CheckCardCallbackV2;

/**
 * Wrapper vacío usado por el SDK/demo de Sunmi.
 * Extiende CheckCardCallbackV2.Stub definiendo todos los métodos,
 * para poder sobreescribir sólo los que nos interesen en clases anónimas.
 *
 * Copiado del demo oficial SunmiPaySdkTestDemo.
 */
public class CheckCardCallbackV2Wrapper extends CheckCardCallbackV2.Stub {
    @Override
    public void findMagCard(Bundle info) throws RemoteException {

    }

    @Override
    public void findICCard(String atr) throws RemoteException {

    }

    @Override
    public void findRFCard(String uuid) throws RemoteException {

    }

    @Override
    public void onError(int code, String message) throws RemoteException {

    }

    @Override
    public void findICCardEx(Bundle info) throws RemoteException {

    }

    @Override
    public void findRFCardEx(Bundle info) throws RemoteException {

    }

    @Override
    public void onErrorEx(Bundle info) throws RemoteException {

    }
}