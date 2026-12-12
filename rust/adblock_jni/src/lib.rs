use std::fs;
use std::path::Path;
use std::sync::RwLock;

use adblock::lists::{FilterSet, ParseOptions};
use adblock::request::Request;
use adblock::resources::Resource;
use adblock::Engine;
use jni::objects::{JClass, JObject, JString};
use jni::sys::{jboolean, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use once_cell::sync::Lazy;
use serde::Serialize;

static ENGINE: Lazy<RwLock<Option<Engine>>> = Lazy::new(|| RwLock::new(None));

#[derive(Serialize)]
struct NetworkCheckPayload {
    matched: bool,
    #[serde(rename = "redirectDataUrl")]
    redirect_data_url: Option<String>,
    exception: Option<String>,
}

#[derive(Serialize)]
struct CosmeticResourcesPayload {
    hide_selectors: Vec<String>,
    injected_script: String,
}

fn read_jstring(env: &mut JNIEnv, input: JString) -> Option<String> {
    if input.is_null() {
        return None;
    }
    env.get_string(&input).ok().map(|s| s.into())
}

fn to_jstring(env: &mut JNIEnv, value: &str) -> jstring {
    env.new_string(value)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

/// Initializes the global adblock-rust Engine from raw filter list rules and uBlock resources JSON.
#[no_mangle]
pub extern "system" fn Java_com_mohamed_mediaforge_core_adblock_AdblockRustEngine_nativeInitFromLists(
    mut env: JNIEnv,
    _this: JObject,
    rules_text: JString,
    resources_json: JString,
) -> jboolean {
    let rules = match read_jstring(&mut env, rules_text) {
        Some(text) => text,
        None => return JNI_FALSE,
    };
    let resources_raw = read_jstring(&mut env, resources_json).unwrap_or_default();

    let mut filter_set = FilterSet::new(false);
    let rule_lines: Vec<&str> = rules.lines().collect();
    filter_set.add_filters(&rule_lines, ParseOptions::default());
    let mut engine = Engine::from_filter_set(filter_set, true);

    if !resources_raw.trim().is_empty() {
        if let Ok(parsed_resources) = serde_json::from_str::<Vec<Resource>>(&resources_raw) {
            engine.use_resources(&parsed_resources);
        }
    }

    match ENGINE.write() {
        Ok(mut guard) => {
            *guard = Some(engine);
            JNI_TRUE
        }
        Err(_) => JNI_FALSE,
    }
}

/// Serializes the active Engine into a compact binary `.dat` file for instant cold-start loading.
#[no_mangle]
pub extern "system" fn Java_com_mohamed_mediaforge_core_adblock_AdblockRustEngine_nativeSerializeToFile(
    mut env: JNIEnv,
    _this: JObject,
    path: JString,
) -> jboolean {
    let file_path = match read_jstring(&mut env, path) {
        Some(p) if !p.trim().is_empty() => p,
        _ => return JNI_FALSE,
    };

    let serialized_bytes = match ENGINE.read() {
        Ok(guard) => match guard.as_ref() {
            Some(engine) => match engine.serialize_raw() {
                Ok(bytes) => bytes,
                Err(_) => return JNI_FALSE,
            },
            None => return JNI_FALSE,
        },
        Err(_) => return JNI_FALSE,
    };

    if let Some(parent) = Path::new(&file_path).parent() {
        let _ = fs::create_dir_all(parent);
    }

    let tmp_path = format!("{file_path}.tmp");
    if fs::write(&tmp_path, &serialized_bytes).is_err() {
        return JNI_FALSE;
    }
    if fs::rename(&tmp_path, &file_path).is_err() {
        let _ = fs::remove_file(&tmp_path);
        return JNI_FALSE;
    }
    JNI_TRUE
}

/// Deserializes a previously compiled binary `.dat` cache file directly into memory.
#[no_mangle]
pub extern "system" fn Java_com_mohamed_mediaforge_core_adblock_AdblockRustEngine_nativeDeserializeFromFile(
    mut env: JNIEnv,
    _this: JObject,
    path: JString,
) -> jboolean {
    let file_path = match read_jstring(&mut env, path) {
        Some(p) if !p.trim().is_empty() => p,
        _ => return JNI_FALSE,
    };

    let bytes = match fs::read(&file_path) {
        Ok(b) if !b.is_empty() => b,
        _ => return JNI_FALSE,
    };

    let mut engine = Engine::default();
    if engine.deserialize(&bytes).is_err() {
        return JNI_FALSE;
    }

    match ENGINE.write() {
        Ok(mut guard) => {
            *guard = Some(engine);
            JNI_TRUE
        }
        Err(_) => JNI_FALSE,
    }
}

/// Evaluates a network request against all active rules and returns JSON:
/// `{"matched": bool, "redirectDataUrl": string|null, "exception": string|null}`
#[no_mangle]
pub extern "system" fn Java_com_mohamed_mediaforge_core_adblock_AdblockRustEngine_nativeCheckNetworkUrl(
    mut env: JNIEnv,
    _this: JObject,
    url: JString,
    source_url: JString,
    request_type: JString,
) -> jstring {
    let target_url = read_jstring(&mut env, url).unwrap_or_default();
    let src_url = read_jstring(&mut env, source_url).unwrap_or_default();
    let req_type = read_jstring(&mut env, request_type).unwrap_or_else(|| "other".to_string());

    let default_payload = NetworkCheckPayload {
        matched: false,
        redirect_data_url: None,
        exception: None,
    };

    let payload = match Request::new(&target_url, &src_url, &req_type) {
        Ok(request) => match ENGINE.read() {
            Ok(guard) => match guard.as_ref() {
                Some(engine) => {
                    let result = engine.check_network_request(&request);
                    NetworkCheckPayload {
                        matched: result.matched,
                        redirect_data_url: result.redirect,
                        exception: result.exception,
                    }
                }
                None => default_payload,
            },
            Err(_) => default_payload,
        },
        Err(_) => default_payload,
    };

    let serialized = serde_json::to_string(&payload).unwrap_or_else(|_| {
        r#"{"matched":false,"redirectDataUrl":null,"exception":null}"#.to_string()
    });
    to_jstring(&mut env, &serialized)
}

/// Returns cosmetic CSS hide selectors and YouTube/site scriptlets for a page URL as JSON:
/// `{"hide_selectors": [..], "injected_script": "..."}`
#[no_mangle]
pub extern "system" fn Java_com_mohamed_mediaforge_core_adblock_AdblockRustEngine_nativeUrlCosmeticResources(
    mut env: JNIEnv,
    _this: JObject,
    url: JString,
) -> jstring {
    let target_url = read_jstring(&mut env, url).unwrap_or_default();

    let payload = match ENGINE.read() {
        Ok(guard) => match guard.as_ref() {
            Some(engine) => {
                let resources = engine.url_cosmetic_resources(&target_url);
                let mut selectors: Vec<String> = resources.hide_selectors.into_iter().collect();
                selectors.sort();
                CosmeticResourcesPayload {
                    hide_selectors: selectors,
                    injected_script: resources.injected_script,
                }
            }
            None => CosmeticResourcesPayload {
                hide_selectors: Vec::new(),
                injected_script: String::new(),
            },
        },
        Err(_) => CosmeticResourcesPayload {
            hide_selectors: Vec::new(),
            injected_script: String::new(),
        },
    };

    let serialized = serde_json::to_string(&payload)
        .unwrap_or_else(|_| r#"{"hide_selectors":[],"injected_script":""}"#.to_string());
    to_jstring(&mut env, &serialized)
}

/// Optional helper allowing Kotlin to check if the native library loaded cleanly.
#[no_mangle]
pub extern "system" fn Java_com_mohamed_mediaforge_core_adblock_AdblockRustEngine_nativeEngineVersion(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    to_jstring(&mut env, "adblock-rust-jni/1.0")
}
