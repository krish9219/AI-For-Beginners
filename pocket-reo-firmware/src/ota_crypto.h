#pragma once
// SHA-256 + ECDSA-P256 verification with mbedtls (same API in the ESP32 SDK and on a PC).
#include <stdint.h>
#include <string.h>
#include <mbedtls/sha256.h>
#include <mbedtls/ecp.h>
#include <mbedtls/ecdsa.h>
#include <mbedtls/bignum.h>

namespace Ota {

struct Sha256 {
    mbedtls_sha256_context c;
    Sha256() { mbedtls_sha256_init(&c); }
    ~Sha256() { mbedtls_sha256_free(&c); }
    void start() { mbedtls_sha256_starts_ret(&c, 0); }
    void update(const uint8_t *p, size_t n) { mbedtls_sha256_update_ret(&c, p, n); }
    void finish(uint8_t out[32]) { mbedtls_sha256_finish_ret(&c, out); }
};

// keys are 65-byte uncompressed P-256 points (0x04 || X || Y). The vendor key is compiled in;
// the developer key (optional) is enrolled from the phone app while developer mode is on.
struct EcdsaVerifier {
    const uint8_t *vendorKey = nullptr;
    const uint8_t *devKey = nullptr;
    bool verify(uint8_t keyId, const uint8_t *msg, size_t n, const uint8_t sig[64]) {
        const uint8_t *key = keyId == 0 ? vendorKey : devKey;
        if (!key || key[0] != 0x04) return false;
        uint8_t h[32];
        mbedtls_sha256_ret(msg, n, h, 0);
        mbedtls_ecp_group g; mbedtls_ecp_point Q; mbedtls_mpi r, s;
        mbedtls_ecp_group_init(&g); mbedtls_ecp_point_init(&Q); mbedtls_mpi_init(&r); mbedtls_mpi_init(&s);
        bool ok = mbedtls_ecp_group_load(&g, MBEDTLS_ECP_DP_SECP256R1) == 0 &&
                  mbedtls_ecp_point_read_binary(&g, &Q, key, 65) == 0 &&
                  mbedtls_ecp_check_pubkey(&g, &Q) == 0 &&
                  mbedtls_mpi_read_binary(&r, sig, 32) == 0 &&
                  mbedtls_mpi_read_binary(&s, sig + 32, 32) == 0 &&
                  mbedtls_ecdsa_verify(&g, h, 32, &Q, &r, &s) == 0;
        mbedtls_ecp_group_free(&g); mbedtls_ecp_point_free(&Q); mbedtls_mpi_free(&r); mbedtls_mpi_free(&s);
        return ok;
    }
};

}  // namespace Ota
