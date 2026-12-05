package org.friesoft.porturl.config;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.ext.MessageBodyReader;
import jakarta.ws.rs.ext.MessageBodyWriter;
import jakarta.ws.rs.ext.Providers;
import org.jboss.resteasy.client.jaxrs.ResteasyClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.admin.client.JacksonProvider;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.spi.StreamMessageBodyReader;
import org.keycloak.representations.idm.UserRepresentation;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.KeyStore;

import static org.junit.jupiter.api.Assertions.*;

class KeycloakAdminConfigTest {

    @Test
    void keycloakAdmin_withCustomTruststore_registersJacksonProviderAndOmitsNullFields(@TempDir Path tempDir) throws Exception {
        Path truststorePath = tempDir.resolve("truststore.jks");
        KeyStore ks = KeyStore.getInstance("JKS");
        ks.load(null, "changeit".toCharArray());
        try (FileOutputStream fos = new FileOutputStream(truststorePath.toFile())) {
            ks.store(fos, "changeit".toCharArray());
        }

        PorturlProperties properties = new PorturlProperties();
        properties.getKeycloak().setTruststorePath(truststorePath.toString());
        properties.getKeycloak().setTruststorePassword("changeit");
        properties.getKeycloak().getAdmin().setServerUrl("https://localhost:8443");
        properties.getKeycloak().getAdmin().setRealm("porturl-local");
        properties.getKeycloak().getAdmin().setClientId("porturl-management-client");
        properties.getKeycloak().getAdmin().setClientSecret("secret");

        KeycloakAdminConfig config = new KeycloakAdminConfig(properties);

        try (Keycloak keycloak = config.keycloakAdmin()) {
            assertNotNull(keycloak);

            Field clientField = Keycloak.class.getDeclaredField("client");
            clientField.setAccessible(true);
            ResteasyClient resteasyClient = assertInstanceOf(ResteasyClient.class, clientField.get(keycloak));

            assertTrue(resteasyClient.getConfiguration().isRegistered(JacksonProvider.class),
                    "Keycloak JacksonProvider must be registered on custom ResteasyClient");
            assertTrue(resteasyClient.getConfiguration().isRegistered(StreamMessageBodyReader.class),
                    "Keycloak StreamMessageBodyReader must be registered on custom ResteasyClient");

            UserRepresentation user = new UserRepresentation();
            user.setUsername("testuser");
            user.setEmail("test@example.com");
            user.setEnabled(true);
            user.setEmailVerified(true);

            Providers providers = assertInstanceOf(Providers.class, resteasyClient.getConfiguration());
            MessageBodyWriter<UserRepresentation> writer = providers.getMessageBodyWriter(
                    UserRepresentation.class, UserRepresentation.class, new Annotation[0], MediaType.APPLICATION_JSON_TYPE);
            assertInstanceOf(JacksonProvider.class, writer);

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            writer.writeTo(user, UserRepresentation.class, UserRepresentation.class, new Annotation[0],
                    MediaType.APPLICATION_JSON_TYPE, new MultivaluedHashMap<>(), baos);

            String json = baos.toString(StandardCharsets.UTF_8);
            assertFalse(json.contains("verifiableCredentials"),
                    "Serialized UserRepresentation must omit null fields like verifiableCredentials, got: " + json);
            assertFalse(json.contains("null"),
                    "Serialized UserRepresentation must omit all null fields, got: " + json);
            assertTrue(json.contains("\"username\":\"testuser\""), "Expected username in JSON: " + json);
            assertTrue(json.contains("\"email\":\"test@example.com\""), "Expected email in JSON: " + json);

            // Also verify unknown fields from newer Keycloak servers are ignored on deserialization
            MessageBodyReader<UserRepresentation> reader = providers.getMessageBodyReader(
                    UserRepresentation.class, UserRepresentation.class, new Annotation[0], MediaType.APPLICATION_JSON_TYPE);
            assertInstanceOf(JacksonProvider.class, reader);

            byte[] payloadWithUnknown = "{\"username\":\"testuser\",\"someFutureField\":true}".getBytes(StandardCharsets.UTF_8);
            UserRepresentation deserialized = reader.readFrom(UserRepresentation.class, UserRepresentation.class,
                    new Annotation[0], MediaType.APPLICATION_JSON_TYPE, new MultivaluedHashMap<>(),
                    new ByteArrayInputStream(payloadWithUnknown));
            assertEquals("testuser", deserialized.getUsername());
        }
    }
}
