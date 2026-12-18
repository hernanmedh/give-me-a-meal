package com.givemeameal.bootstrap;

import com.givemeameal.support.PostgresPantrySupport;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import static org.assertj.core.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DatabaseFoundationIT {
    final PostgresPantrySupport server=new PostgresPantrySupport();
    @BeforeAll void start() throws Exception { server.start(); }
    @AfterAll void stop() { server.close(); }

    @Test void runtimeCannotRewriteAuditHistoryOrChangeSchemaAndConstraintsRejectInvalidBalances() {
        String user=UUID.randomUUID().toString();var stock=server.add(user,"chicken","1","g");
        for(String sql:List.of("UPDATE pantry_inventory_event SET action='SET'", "DELETE FROM pantry_inventory_event",
                "ALTER TABLE pantry_stock ADD COLUMN forbidden TEXT", "DELETE FROM pantry_stock")) {
            assertThatThrownBy(()->server.runtime.sql(sql).update()).isInstanceOf(org.springframework.dao.DataAccessException.class);
        }
        UUID id=UUID.fromString(stock.path("id").asString());
        for(String quantity:List.of("-1","0.0001","1000000000000","NaN","Infinity","-Infinity")) {
            assertThatThrownBy(()->server.admin.sql("UPDATE pantry_stock SET quantity=CAST(:q AS numeric) WHERE id=:id")
                    .param("q",quantity).param("id",id).update()).isInstanceOf(org.springframework.dao.DataAccessException.class);
        }
        for(String location:Arrays.asList(null,"FREEZER"))for(String expiry:Arrays.asList(null,"2026-12-01")) {
            String owner=UUID.randomUUID().toString();var body=new LinkedHashMap<String,Object>();
            body.put("ingredientName","chicken");body.put("quantity","1");body.put("unit","g");body.put("location",location);body.put("expiryDate",expiry);
            var entry=server.ok(owner,"POST","/stock/additions",body,201).path("stock");
            assertThatThrownBy(()->server.admin.sql("""
                    INSERT INTO pantry_stock(pantry_id,id,ingredient_id,unit,location,expiry_date,quantity,revision)
                    SELECT pantry_id,:id,ingredient_id,unit,location,expiry_date,0,1 FROM pantry_stock WHERE id=:source
                    """).param("id",UUID.randomUUID()).param("source",UUID.fromString(entry.path("id").asString())).update())
                    .isInstanceOf(org.springframework.dao.DataAccessException.class);
        }
        var foreign=server.ok(UUID.randomUUID().toString(),"POST","/ingredients",Map.of("name","private spice"),201);
        assertThatThrownBy(()->server.admin.sql("UPDATE pantry_stock SET ingredient_id=:ingredient WHERE id=:id")
                .param("ingredient",UUID.fromString(foreign.path("id").asString())).param("id",id).update())
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
        assertThatThrownBy(()->server.admin.sql("UPDATE pantry_stock SET quantity=0,merged_into_id=id WHERE id=:id").param("id",id).update())
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
    }

    @Test void lockTimeoutIsSanitizedAndSameKeyCanRecoverAfterRollback() throws Exception {
        String user=UUID.randomUUID().toString();UUID pantry=server.pantry(user),key=UUID.randomUUID();
        var body=Map.of("ingredientName","chicken","quantity","1","unit","g");
        try(var connection=DriverManager.getConnection(server.postgres.getJdbcUrl(),server.postgres.getUsername(),server.postgres.getPassword())) {
            connection.setAutoCommit(false);
            try(var statement=connection.prepareStatement("SELECT id FROM pantry WHERE id=? FOR UPDATE")) {
                statement.setObject(1,pantry);statement.executeQuery().close();
            }
            var response=server.request(user,"POST","/stock/additions",body,key).expect(503);
            assertThat(response.json().path("code").asString()).isEqualTo("WRITE_BUSY");
            assertThat(response.body()).doesNotContain("SELECT","password","pantry_stock");
            connection.rollback();
        }
        assertThat(server.count("pantry_command_receipt",user)).isZero();
        server.request(user,"POST","/stock/additions",body,key).expect(201);
        assertThat(server.count("pantry_inventory_event",user)).isEqualTo(1);
    }

    @Test void migrationFailureRollsBackDdlAndChecksumDriftFailsClosed(@TempDir Path directory) throws Exception {
        var migration=directory.resolve("V1__foundation.sql");
        Files.writeString(migration,"CREATE TABLE marker(id int); SELECT deliberately_missing_function();");
        String schema="isolated_"+UUID.randomUUID().toString().replace("-","");
        var flyway=Flyway.configure().dataSource(server.postgres.getJdbcUrl(),server.postgres.getUsername(),server.postgres.getPassword())
                .schemas(schema).locations("filesystem:"+directory).load();
        assertThatThrownBy(flyway::migrate).isInstanceOf(org.flywaydb.core.api.FlywayException.class);
        assertThat(server.admin.sql("SELECT count(*) FROM information_schema.tables WHERE table_schema=:schema AND table_name='marker'")
                .param("schema",schema).query(Long.class).single()).isZero();
        assertThatThrownBy(()->new org.springframework.boot.builder.SpringApplicationBuilder(
                com.givemeameal.GiveMeAMealApplication.class, PostgresPantrySupport.Boundary.class)
                .initializers(context->context.getBeanFactory().registerSingleton("testClock",new PostgresPantrySupport.TestClock()))
                .properties("server.port=0","spring.main.banner-mode=off","logging.level.root=OFF",
                        "PANTRY_DATABASE_URL="+server.postgres.getJdbcUrl(),"PANTRY_DATABASE_USER=pantry_runtime",
                        "PANTRY_DATABASE_PASSWORD=fixture-only","PANTRY_MIGRATION_USER="+server.postgres.getUsername(),
                        "PANTRY_MIGRATION_PASSWORD="+server.postgres.getPassword(),"PANTRY_JWT_ISSUER="+PostgresPantrySupport.ISSUER,
                        "PANTRY_JWT_AUDIENCE=pantry","spring.flyway.schemas="+schema,"spring.flyway.locations=filesystem:"+directory)
                .run()).hasRootCauseInstanceOf(java.sql.SQLException.class);
        Files.writeString(migration,"CREATE TABLE marker(id int);");
        flyway.migrate();
        Files.writeString(migration,"CREATE TABLE marker(id bigint);");
        assertThatThrownBy(flyway::migrate).isInstanceOf(org.flywaydb.core.api.FlywayException.class).hasMessageContaining("checksum");
    }

    @Test void failureAfterStockWriteRollsBackAndDoesNotExposeDatabaseDiagnostics() {
        String user=UUID.randomUUID().toString();var stock=server.add(user,"chicken","1","g");
        server.admin.sql("CREATE FUNCTION reject_fixture_event() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'synthetic secret SQL diagnostic'; END $$").update();
        server.admin.sql("CREATE TRIGGER reject_fixture_event BEFORE INSERT ON pantry_inventory_event FOR EACH ROW EXECUTE FUNCTION reject_fixture_event()").update();
        try {
            var response=server.request(user,"POST","/stock/additions",Map.of("ingredientName","chicken","quantity","2","unit","g")).expect(500);
            assertThat(response.json().path("code").asString()).isEqualTo("INTERNAL_ERROR");
            assertThat(response.json().path("correlationId").asString()).isNotBlank();
            assertThat(response.body()).doesNotContain("synthetic","secret","SQL","diagnostic");
            assertThat(server.ok(user,"GET","/stock/"+stock.path("id").asString(),null,200).path("quantity").asString()).isEqualTo("1.000");
            assertThat(server.count("pantry_inventory_event",user)).isEqualTo(1);
            assertThat(server.count("pantry_command_receipt",user)).isEqualTo(1);
        } finally {
            server.admin.sql("DROP TRIGGER reject_fixture_event ON pantry_inventory_event").update();
            server.admin.sql("DROP FUNCTION reject_fixture_event()").update();
        }
    }
}
