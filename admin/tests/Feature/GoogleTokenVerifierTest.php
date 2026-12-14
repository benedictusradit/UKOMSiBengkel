<?php

namespace Tests\Feature;

use App\Services\GoogleTokenVerifier;
use Firebase\JWT\JWT;
use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\Http;
use Illuminate\Validation\ValidationException;
use Tests\TestCase;

class GoogleTokenVerifierTest extends TestCase
{
    private const PRIVATE_KEY = <<<'PEM'
-----BEGIN PRIVATE KEY-----
MIIEvgIBADANBgkqhkiG9w0BAQEFAASCBKgwggSkAgEAAoIBAQDEjvoAtVkSgltF
OMnk+45MnZ6vu0LHnlU6alZLxN6rgIcbH77GnWAMLqXTcFvuR3knFrWRDup9/Y2o
/d5az3o1EgIJJzS6//e+pFjLaIC90KJHLslz9cFc/jD9CkHAKkio9KJ8AGBfUWq5
rwydhH5YWoQwUGvE2IU4mLNyqn2i+Ju6L/0Zks2XCx+MgcbPXOqfkQSSY3R59+OB
OCxaRLN85RMTajYw5hrWVyXxaHoMFpj95qc5VKiIhum1FezD+O7Ifs+dvdWMpKro
isSkiYBkShFs1Zv+R5K1sky09aNV+1X739n6ocdE49IsQgLMF3Mx7wgAMXfPtdFV
lWT88wchAgMBAAECggEAOC639fDf+2LoTLJtPvbKV0rsW0WW0nEG4nIXpYOps/LC
a3XY9XNxSzogKv4gQM0MK6iZkFNnokiRr76Uyncocrfpfg1HTLYybbsTKF0AA4F5
iQguC+ewc/CyNvmyDofnieeW9AO1iDlA3L9Ux0diR8Xjp92s2DCdb65yCHIEBEs0
E2/h1Az2FTEE6nFdCbPbKF8GRyhQLGBlWB+205lwL5ea2ua2nbj7PMJO3Vmld+Er
i93CsOW6IYOYtGQXHn7EKMd3Z9UMy1phv6kpQTuWZep4UEpAu94BLVfAh1jF1pbW
CTEqwMgw+OCWc8QqZUO/bsJQ2PhHiFkQ1kyPwa3xewKBgQDj1iiiGdrBLj7drEBP
sxJG/UAC14Ie8UPQx6OM8mpKkwDnsT8iSW+dxi1rVUBxxCBMXU2U4WB4QtHcjOd4
RGivkUnV7ELXE00Y40MSKVLUvV9U5DkoWD+tenS3ZwhJ+VoULDhM9+32jQ4ot/5Q
4W/wwO7/eBPPy/7yNPgeYVhDSwKBgQDc2we6R6A9hfB90qP2wDl9e2gWNMYNVV2l
Uh7iF4bwtpB3JC9OopIddW9XoZTn3WKeJSJhglHiBFiXKgP5UV3n4cPMEKGV2QXV
Bl4lF+k8lnG72MaHgPVUVrsZ5fVQWdbzDZfgZtdnuHnh/+VlkmySY79Zq5IeYbAX
NwHz//cvwwKBgQC0J0oX61OzPwsMo0BzBMimA2hTFu9X4jRaaRGkyKZNc3HawqeG
SAUO/344ib+cdZWIbJqE57UtQsDIoU4CJi2U7dAxbFDp2eQzkrgdKznI6DjyWkfr
4+PuG48g2kKOo7Gbk9+s1LqAIscYYWyhrbCi8RvKO7uGqupbwJCVDSoKgwKBgQCs
zbv4Jr7cJIaNDFk6YiEZa4t/hH9KQ3boOZ7sbFgq082pSuiw8Ea/QfmCaW0nFnNp
JckG3n7PB3OBo2BEnUOKgX0/l+u2YX5MtZTIFTNrMpN+1RhRQbey68Gte947pm+m
8QXakN0NzKuhByYoGS9WQzGfKb1EhE7RezrN/YMdHQKBgGL2cd5jGuv487xL4olt
tL6CE6KM3XcTsrEuWLqw1lmQ+Nssh+cqbPE1mAt2VT+CkcqCMwuIHioa1GcFiDhl
DnEam5YfrZ/hM+YdAEwP4udpwiRLDrpmCB2BDV6/+7InoNsRNGSVCkyN8VUX4qvM
UPkLzLIgVrt5BrQyLS1G2bic
-----END PRIVATE KEY-----
PEM;

    private string $privateKeyPem = '';

    private string $keyId = 'test-key-id';

    protected function setUp(): void
    {
        parent::setUp();

        $this->privateKeyPem = self::PRIVATE_KEY;
        $resource = openssl_pkey_get_private($this->privateKeyPem);
        $this->assertNotFalse($resource);

        $details = openssl_pkey_get_details($resource);
        $this->assertIsArray($details);

        $base64Url = static fn (string $value): string => rtrim(strtr(base64_encode($value), '+/', '-_'), '=');

        Http::fake([
            'https://www.googleapis.com/oauth2/v3/certs' => Http::response([
                'keys' => [[
                    'kty' => 'RSA',
                    'alg' => 'RS256',
                    'use' => 'sig',
                    'kid' => $this->keyId,
                    'n' => $base64Url($details['rsa']['n']),
                    'e' => $base64Url($details['rsa']['e']),
                ]],
            ]),
        ]);

        Cache::flush();
        config(['services.google.client_id' => 'test-web-client-id']);
    }

    private function token(array $overrides = []): string
    {
        $payload = array_merge([
            'iss' => 'https://accounts.google.com',
            'aud' => 'test-web-client-id',
            'sub' => 'google-sub-123',
            'email' => 'google.user@example.test',
            'email_verified' => true,
            'name' => 'Google User',
            'iat' => time(),
            'exp' => time() + 300,
        ], $overrides);

        return JWT::encode($payload, $this->privateKeyPem, 'RS256', $this->keyId);
    }

    public function test_it_verifies_a_google_signed_token(): void
    {
        $claims = app(GoogleTokenVerifier::class)->verify($this->token());

        $this->assertSame('google-sub-123', $claims['sub']);
        $this->assertSame('google.user@example.test', $claims['email']);
    }

    public function test_it_rejects_a_token_for_another_audience(): void
    {
        $this->expectException(ValidationException::class);

        app(GoogleTokenVerifier::class)->verify($this->token(['aud' => 'another-client-id']));
    }

    public function test_it_rejects_an_unverified_google_email(): void
    {
        $this->expectException(ValidationException::class);

        app(GoogleTokenVerifier::class)->verify($this->token(['email_verified' => false]));
    }

    public function test_it_rejects_an_expired_token(): void
    {
        $this->expectException(ValidationException::class);

        app(GoogleTokenVerifier::class)->verify($this->token([
            'iat' => time() - 600,
            'exp' => time() - 300,
        ]));
    }
}
