use std::sync::{Mutex, OnceLock};

use btleplug::platform;
use buttplug_client::{
    ButtplugClient,
    device::{ClientDeviceCommandValue, ClientDeviceOutputCommand},
};
use buttplug_client_in_process::ButtplugInProcessClientConnectorBuilder;
use buttplug_core::message::OutputType;
use buttplug_server::{ButtplugServerBuilder, device::ServerDeviceManagerBuilder};
use buttplug_server_device_config::load_protocol_configs;
use buttplug_server_hwmgr_btleplug::BtlePlugCommunicationManagerBuilder;
use jni::{
    Env, EnvUnowned,
    objects::{JClass, JString},
    sys::jdouble,
};
use serde_json::json;
use tokio::runtime::{Builder, Runtime};

struct EmbeddedEngine {
    runtime: Runtime,
    client: ButtplugClient,
}

static ENGINE: OnceLock<Mutex<Option<EmbeddedEngine>>> = OnceLock::new();

fn init_logging() {
    #[cfg(target_os = "android")]
    {
        use std::sync::Once;
        static LOGGER: Once = Once::new();
        LOGGER.call_once(|| {
            android_logger::init_once(
                android_logger::Config::default()
                    .with_max_level(log::LevelFilter::Debug)
                    .with_tag("buzzy_buttplug"),
            );
        });
    }
}

fn engine_store() -> &'static Mutex<Option<EmbeddedEngine>> {
    ENGINE.get_or_init(|| Mutex::new(None))
}

fn run_jni<'caller, F>(mut env: EnvUnowned<'caller>, operation: F) -> JString<'caller>
where
    F: FnOnce(&mut Env<'caller>) -> String,
{
    env.with_env(|env| {
        let value = operation(env);
        env.new_string(value)
    })
    .resolve::<jni::errors::ThrowRuntimeExAndDefault>()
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

fn build_client(runtime: &Runtime) -> Result<ButtplugClient, String> {
    // `in_process_client()` builds its server with an empty device configuration,
    // which makes every advertisement fail with "No viable protocols". Load the
    // bundled device config explicitly so devices can actually be identified.
    //
    // The whole setup runs inside the runtime because registering the BLE
    // communication manager spawns tasks, which panics outside of a runtime.
    runtime.block_on(async {
        let mut config_builder = load_protocol_configs(&None, &None, false)
            .map_err(|error| format!("failed to load device configuration: {error}"))?;
        let configuration = config_builder
            .finish()
            .map_err(|error| format!("failed to initialize device configuration: {error}"))?;

        let mut device_manager_builder = ServerDeviceManagerBuilder::new(configuration);
        device_manager_builder.comm_manager(BtlePlugCommunicationManagerBuilder::default());
        let device_manager = device_manager_builder
            .finish()
            .map_err(|error| format!("failed to initialize device manager: {error}"))?;

        let server = ButtplugServerBuilder::new(device_manager)
            .finish()
            .map_err(|error| format!("failed to initialize server: {error}"))?;
        let connector = ButtplugInProcessClientConnectorBuilder::default()
            .server(server)
            .finish();

        let client = ButtplugClient::new("Buzzy");
        client
            .connect(connector)
            .await
            .map_err(|error| format!("failed to connect to in-process server: {error}"))?;
        Ok(client)
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_app_buzzy_NativeButtplug_initialize<'caller>(
    env: EnvUnowned<'caller>,
    _class: JClass<'caller>,
) -> JString<'caller> {
    run_jni(env, |env| {
        init_logging();
        log::info!("initialize: requested");
        let mut guard = match engine_store().lock() {
            Ok(guard) => guard,
            Err(poisoned) => poisoned.into_inner(),
        };
        if guard.is_some() {
            log::info!("initialize: engine already running");
            return "{\"ok\":true}".to_owned();
        }

        if let Err(error) = platform::init(env) {
            log::error!("initialize: btleplug platform init failed: {error}");
            return json_error(error);
        }

        let runtime = match Builder::new_multi_thread()
            .enable_all()
            .thread_name("buzzy-buttplug")
            .build()
        {
            Ok(runtime) => runtime,
            Err(error) => {
                log::error!("initialize: tokio runtime creation failed: {error}");
                return json_error(error);
            }
        };

        let client = match build_client(&runtime) {
            Ok(client) => client,
            Err(error) => {
                log::error!("initialize: {error}");
                return json_error(error);
            }
        };
        log::info!("initialize: embedded Buttplug client ready");
        *guard = Some(EmbeddedEngine { runtime, client });
        "{\"ok\":true}".to_owned()
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_app_buzzy_NativeButtplug_startScanning<'caller>(
    env: EnvUnowned<'caller>,
    _class: JClass<'caller>,
) -> JString<'caller> {
    run_jni(env, |_env| {
        log::info!("startScanning: requested");
        with_engine(|engine| {
            let result = engine.runtime.block_on(engine.client.start_scanning());
            match &result {
                Ok(()) => log::info!("startScanning: scanning started"),
                Err(error) => log::error!("startScanning: failed: {error}"),
            }
            result
                .map(|_| "{\"ok\":true}".to_owned())
                .unwrap_or_else(json_error)
        })
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_app_buzzy_NativeButtplug_stopScanning<'caller>(
    env: EnvUnowned<'caller>,
    _class: JClass<'caller>,
) -> JString<'caller> {
    run_jni(env, |_env| {
        with_engine(|engine| {
            engine
                .runtime
                .block_on(engine.client.stop_scanning())
                .map(|_| "{\"ok\":true}".to_owned())
                .unwrap_or_else(json_error)
        })
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_app_buzzy_NativeButtplug_getDevicesJson<'caller>(
    env: EnvUnowned<'caller>,
    _class: JClass<'caller>,
) -> JString<'caller> {
    run_jni(env, |_env| {
        with_engine(|engine| {
            let devices = engine.client.devices();
            if devices.is_empty() {
                log::debug!("getDevicesJson: no devices connected");
            } else {
                for (index, device) in devices.iter() {
                    log::debug!(
                        "getDevicesJson: device {index} = {} (vibrate: {})",
                        device.name(),
                        device.output_available(OutputType::Vibrate)
                    );
                }
            }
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
        })
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_app_buzzy_NativeButtplug_setVibration<'caller>(
    env: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    intensity: jdouble,
) -> JString<'caller> {
    let intensity = intensity.clamp(0.0, 1.0);
    run_jni(env, |_env| {
        log::debug!("setVibration: intensity {intensity}");
        with_engine(|engine| {
            let output =
                ClientDeviceOutputCommand::Vibrate(ClientDeviceCommandValue::Percent(intensity));
            let devices = engine.client.devices();
            let mut errors = Vec::new();
            for device in devices.values() {
                if !device.output_available(OutputType::Vibrate) {
                    continue;
                }
                if let Err(error) = engine.runtime.block_on(device.run_output(&output)) {
                    errors.push(error.to_string());
                }
            }
            if errors.is_empty() {
                "{\"ok\":true}".to_owned()
            } else {
                json_error(errors.join("; "))
            }
        })
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_app_buzzy_NativeButtplug_stopAll<'caller>(
    env: EnvUnowned<'caller>,
    _class: JClass<'caller>,
) -> JString<'caller> {
    run_jni(env, |_env| {
        with_engine(|engine| {
            engine
                .runtime
                .block_on(engine.client.stop_all_devices())
                .map(|_| "{\"ok\":true}".to_owned())
                .unwrap_or_else(json_error)
        })
    })
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_app_buzzy_NativeButtplug_shutdown<'caller>(
    env: EnvUnowned<'caller>,
    _class: JClass<'caller>,
) -> JString<'caller> {
    run_jni(env, |_env| {
        let mut guard = match engine_store().lock() {
            Ok(guard) => guard,
            Err(poisoned) => poisoned.into_inner(),
        };
        if let Some(engine) = guard.take() {
            let _ = engine
                .runtime
                .block_on(engine.client.stop_all_devices());
            let _ = engine.runtime.block_on(engine.client.disconnect());
        }
        "{\"ok\":true}".to_owned()
    })
}
