use std::sync::{Mutex, OnceLock};

use btleplug::platform;
use buttplug_client::{
    ButtplugClient,
    device::{ClientDeviceCommandValue, ClientDeviceOutputCommand},
};
use buttplug_client_in_process::in_process_client;
use buttplug_core::message::OutputType;
use jni::{JNIEnv, objects::JClass, sys::{jdouble, jstring}};
use serde_json::json;
use tokio::runtime::{Builder, Runtime};

struct EmbeddedEngine {
    runtime: Runtime,
    client: ButtplugClient,
}

static ENGINE: OnceLock<Mutex<Option<EmbeddedEngine>>> = OnceLock::new();

fn engine_store() -> &'static Mutex<Option<EmbeddedEngine>> {
    ENGINE.get_or_init(|| Mutex::new(None))
}

fn java_string(env: &mut JNIEnv<'_>, value: String) -> jstring {
    env.new_string(value)
        .map(|string| string.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

fn json_error(message: impl ToString) -> String {
    json!({ "error": message.to_string() }).to_string()
}

fn with_engine(operation: impl FnOnce(&EmbeddedEngine) -> String) -> String {
    let guard = match engine_store().lock() {
        Ok(guard) => guard,
        Err(poisoned) => poisoned.into_inner(),
    };
    match guard.as_ref() {
        Some(engine) => operation(engine),
        None => json_error("The embedded Buttplug engine is not initialized."),
    }
}

#[no_mangle]
pub extern "system" fn Java_app_buzzy_NativeButtplug_initialize(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
) -> jstring {
    let mut guard = match engine_store().lock() {
        Ok(guard) => guard,
        Err(poisoned) => poisoned.into_inner(),
    };
    if guard.is_some() {
        return java_string(&mut env, "{\"ok\":true}".to_owned());
    }

    if let Err(error) = platform::init(&env) {
        return java_string(&mut env, json_error(error));
    }

    let runtime = match Builder::new_multi_thread()
        .enable_all()
        .thread_name("buzzy-buttplug")
        .build()
    {
        Ok(runtime) => runtime,
        Err(error) => return java_string(&mut env, json_error(error)),
    };

    let client = runtime.block_on(in_process_client("Buzzy"));
    *guard = Some(EmbeddedEngine { runtime, client });
    java_string(&mut env, "{\"ok\":true}".to_owned())
}

#[no_mangle]
pub extern "system" fn Java_app_buzzy_NativeButtplug_startScanning(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
) -> jstring {
    let result = with_engine(|engine| {
        engine
            .runtime
            .block_on(engine.client.start_scanning())
            .map(|_| "{\"ok\":true}".to_owned())
            .unwrap_or_else(json_error)
    });
    java_string(&mut env, result)
}

#[no_mangle]
pub extern "system" fn Java_app_buzzy_NativeButtplug_stopScanning(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
) -> jstring {
    let result = with_engine(|engine| {
        engine
            .runtime
            .block_on(engine.client.stop_scanning())
            .map(|_| "{\"ok\":true}".to_owned())
            .unwrap_or_else(json_error)
    });
    java_string(&mut env, result)
}

#[no_mangle]
pub extern "system" fn Java_app_buzzy_NativeButtplug_getDevicesJson(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
) -> jstring {
    let result = with_engine(|engine| {
        let devices = engine.client.devices();
        let values = devices
            .iter()
            .map(|(index, device)| {
                json!({
                    "id": index,
                    "name": device.name(),
                    "canVibrate": device.output_available(OutputType::Vibrate),
                })
            })
            .collect::<Vec<_>>();
        serde_json::to_string(&values).unwrap_or_else(json_error)
    });
    java_string(&mut env, result)
}

#[no_mangle]
pub extern "system" fn Java_app_buzzy_NativeButtplug_setVibration(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    intensity: jdouble,
) -> jstring {
    let intensity = intensity.clamp(0.0, 1.0);
    let result = with_engine(|engine| {
        let output = ClientDeviceOutputCommand::Vibrate(
            ClientDeviceCommandValue::Percent(intensity),
        );
        let devices = engine.client.devices();
        let mut errors = Vec::new();
        for device in devices.values() {
            if !device.output_available(OutputType::Vibrate) {
                continue;
            }
            if let Err(error) = engine
                .runtime
                .block_on(device.run_output(&output))
            {
                errors.push(error.to_string());
            }
        }
        if errors.is_empty() {
            "{\"ok\":true}".to_owned()
        } else {
            json_error(errors.join("; "))
        }
    });
    java_string(&mut env, result)
}

#[no_mangle]
pub extern "system" fn Java_app_buzzy_NativeButtplug_stopAll(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
) -> jstring {
    let result = with_engine(|engine| {
        engine
            .runtime
            .block_on(engine.client.stop_all_devices())
            .map(|_| "{\"ok\":true}".to_owned())
            .unwrap_or_else(json_error)
    });
    java_string(&mut env, result)
}

#[no_mangle]
pub extern "system" fn Java_app_buzzy_NativeButtplug_shutdown(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
) -> jstring {
    let mut guard = match engine_store().lock() {
        Ok(guard) => guard,
        Err(poisoned) => poisoned.into_inner(),
    };
    if let Some(engine) = guard.take() {
        let _ = engine.runtime.block_on(engine.client.stop_all_devices());
        let _ = engine.runtime.block_on(engine.client.disconnect());
    }
    java_string(&mut env, "{\"ok\":true}".to_owned())
}