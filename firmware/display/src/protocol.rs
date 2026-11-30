//! Wire protocol shared with the phone.
//!
//! Two kinds of write arrive on the same characteristic:
//!
//! ```text
//! pairing : {"v":1,"secret":"<base64url>","svc":"<uuid>","key":"<llave>"}
//! payment : {"v":1,"id":7,"amount_minor":3500000,"epoch_ms":1700000000000,
//!            "sig":"<base64url hmac-sha256>"}
//! ```
//!
//! The pairing frame carries no `t` field: it is recognised by the presence of
//! `secret`. The payment signature covers `pay|<id>|<amount_minor>|<epoch_ms>`
//! with the secret as key, so a device that never paired rejects everything.

use hmac::{Hmac, Mac};
use sha2::Sha256;

type HmacSha256 = Hmac<Sha256>;

/// How long an amount stays on screen after a payment.
const AMOUNT_VISIBLE_MS: u64 = 8_000;

pub enum Frame {
    Pair { secret: Vec<u8>, key: Option<String> },
    Pay { id: i64, amount_minor: i64, epoch_ms: i64, sig: String },
}

impl Frame {
    /// Parses a write. Anything malformed is ignored, never drawn.
    pub fn parse(text: &str) -> Frame {
        let Ok(value) = serde_json::from_str::<serde_json::Value>(text) else {
            return Frame::Pair { secret: Vec::new(), key: None };
        };
        if value.get("v").and_then(|v| v.as_i64()) != Some(1) {
            return Frame::Pair { secret: Vec::new(), key: None };
        }
        if let Some(secret) = value.get("secret").and_then(|v| v.as_str()) {
            let decoded = base64::Engine::decode(
                &base64::engine::general_purpose::URL_SAFE_NO_PAD,
                secret,
            )
            .unwrap_or_default();
            let key = value.get("key").and_then(|v| v.as_str()).map(str::to_string);
            return Frame::Pair { secret: decoded, key };
        }
        Frame::Pay {
            id: value.get("id").and_then(|v| v.as_i64()).unwrap_or(0),
            amount_minor: value.get("amount_minor").and_then(|v| v.as_i64()).unwrap_or(0),
            epoch_ms: value.get("epoch_ms").and_then(|v| v.as_i64()).unwrap_or(0),
            sig: value
                .get("sig")
                .and_then(|v| v.as_str())
                .unwrap_or_default()
                .to_string(),
        }
    }
}

pub struct DisplayState {
    pub passkey: u32,
    secret: Option<Vec<u8>>,
    pub key: Option<String>,
    pub amount: Option<i64>,
    shown_at: u64,
    uptime_ms: u64,
}

impl DisplayState {
    pub fn booting() -> Self {
        // The passkey is what the app must type. A fixed value is wrong on a
        // shared shop; 100000..999999 keeps six digits.
        let passkey = 100_000 + (esp_idf_svc::sys::esp_random() % 900_000);
        Self {
            passkey,
            secret: None,
            key: None,
            amount: None,
            shown_at: 0,
            uptime_ms: 0,
        }
    }

    pub fn paired(&self) -> bool {
        self.secret.is_some()
    }

    pub fn apply_pairing(&mut self, secret: Vec<u8>, key: Option<String>) {
        if secret.is_empty() {
            return;
        }
        self.secret = Some(secret);
        if key.is_some() {
            self.key = key;
        }
    }

    /// Returns true only when the signature verified and the amount was shown.
    pub fn apply_pay(&mut self, id: i64, amount_minor: i64, epoch_ms: i64, sig: &str) -> bool {
        let Some(secret) = self.secret.as_ref() else {
            return false;
        };
        if amount_minor <= 0 {
            return false;
        }
        let Ok(mut mac) = HmacSha256::new_from_slice(secret) else {
            return false;
        };
        mac.update(format!("pay|{id}|{amount_minor}|{epoch_ms}").as_bytes());
        let Ok(expected) = base64::Engine::decode(
            &base64::engine::general_purpose::URL_SAFE_NO_PAD,
            sig,
        ) else {
            return false;
        };
        if mac.verify_slice(&expected).is_err() {
            return false;
        }
        self.amount = Some(amount_minor);
        self.shown_at = self.uptime_ms;
        true
    }

    pub fn tick(&mut self) {
        self.uptime_ms += 250;
        if self.amount.is_some() && self.uptime_ms - self.shown_at >= AMOUNT_VISIBLE_MS {
            self.amount = None;
        }
    }
}

/// 3500000 centavos -> "$ 35.000"
pub fn format_cop(amount_minor: i64) -> heapless::String<16> {
    let pesos = amount_minor / 100;
    let digits = pesos.to_string();
    let mut out = heapless::String::<16>::new();
    let _ = out.push_str("$ ");
    let mut acc = 0usize;
    for (index, ch) in digits.chars().enumerate() {
        if index > 0 && (digits.len() - index) % 3 == 0 {
            let _ = out.push('.');
            acc += 1;
        }
        let _ = out.push(ch);
        acc += 1;
        let _ = acc;
    }
    out
}
