/**
 * SunmiP3RN - Demo lectura de tarjeta IC / NFC / MAG
 */

import React, {useState} from 'react';
import {
  Alert,
  Button,
  SafeAreaView,
  StatusBar,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import {
  initializeSunmi,
  readICCard,
  readMagCard,
  readNFCCard,
  stopRead,
} from './src/native-modules/sunmiCard';

function App(): React.JSX.Element {
  const [pan, setPan] = useState('');
  const [info, setInfo] = useState('');
  const [lastType, setLastType] = useState<string | null>(null);

  const handleInit = async () => {
    try {
      await initializeSunmi();
      Alert.alert('SUNMI', 'SDK inicializado correctamente');
    } catch (e: any) {
      Alert.alert('Error al inicializar', e?.message ?? String(e));
    }
  };

  const handleReadMag = async () => {
    try {
      const result = await readMagCard();
      setLastType('MAG');
      setPan(result.pan);
      setInfo(`track2: ${result.track2 ?? ''}`);
    } catch (e: any) {
      Alert.alert('Error MAG', e?.message ?? String(e));
    }
  };

  const handleReadIC = async () => {
    try {
      const result = await readICCard();
      setLastType('IC');
      setPan('');
      setInfo(`ATR: ${result.atr ?? ''} | cardType: ${result.cardType ?? ''}`);
    } catch (e: any) {
      Alert.alert('Error IC', e?.message ?? String(e));
    }
  };

  const handleReadNFC = async () => {
    try {
      const result = await readNFCCard();
      setLastType('NFC');
      setPan('');
      setInfo(
        `UUID: ${result.uuid ?? ''} | ATS: ${result.ats ?? ''} | cardType: ${
          result.cardType ?? ''
        }`,
      );
    } catch (e: any) {
      Alert.alert('Error NFC', e?.message ?? String(e));
    }
  };

  const handleStop = async () => {
    try {
      await stopRead();
      Alert.alert('SUNMI', 'Lectura cancelada');
    } catch (e: any) {
      Alert.alert('Error al cancelar', e?.message ?? String(e));
    }
  };

  return (
    <SafeAreaView style={styles.container}>
      <StatusBar barStyle="light-content" />
      <Text style={styles.title}>SUNMI P3 - Demo Lectura Tarjeta</Text>

      <View style={styles.buttonRow}>
        <Button title="Inicializar SDK" onPress={handleInit} />
      </View>

      <View style={styles.buttonRow}>
        <Button title="Leer MAG" onPress={handleReadMag} />
      </View>

      <View style={styles.buttonRow}>
        <Button title="Leer IC" onPress={handleReadIC} />
      </View>

      <View style={styles.buttonRow}>
        <Button title="Leer NFC" onPress={handleReadNFC} />
      </View>

      <View style={styles.buttonRow}>
        <Button title="Detener lectura" onPress={handleStop} />
      </View>

      <View style={styles.resultContainer}>
        <Text style={styles.label}>Último tipo:</Text>
        <Text style={styles.value}>{lastType ?? '---'}</Text>
      </View>

      <View style={styles.resultContainer}>
        <Text style={styles.label}>PAN:</Text>
        <Text style={styles.value}>{pan || '---'}</Text>
      </View>

      <View style={styles.resultContainer}>
        <Text style={styles.label}>Info adicional:</Text>
        <Text style={styles.value}>{info || '---'}</Text>
      </View>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    backgroundColor: '#020617',
    padding: 16,
  },
  title: {
    fontSize: 20,
    fontWeight: '700',
    color: '#e5e7eb',
    marginBottom: 24,
  },
  buttonRow: {
    marginBottom: 12,
  },
  resultContainer: {
    marginTop: 16,
  },
  label: {
    color: '#9ca3af',
    fontSize: 14,
  },
  value: {
    color: '#e5e7eb',
    fontSize: 16,
    marginTop: 4,
  },
});

export default App;
