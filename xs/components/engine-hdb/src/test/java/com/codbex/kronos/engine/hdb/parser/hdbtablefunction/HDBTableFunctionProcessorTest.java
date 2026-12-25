/*
 * Copyright (c) 2022 codbex or an codbex affiliate company and contributors
 *
 * All rights reserved. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 *
 * SPDX-FileCopyrightText: 2022 codbex or an codbex affiliate company and contributors
 * SPDX-License-Identifier: EPL-2.0
 */
package com.codbex.kronos.engine.hdb.parser.hdbtablefunction;

import com.codbex.kronos.engine.hdb.domain.HDBTableFunction;
import com.codbex.kronos.engine.hdb.parser.Constants;
import com.codbex.kronos.engine.hdb.parser.HDBDataStructureModelBuilder;
import com.codbex.kronos.engine.hdb.processors.HDBTableFunctionCreateProcessor;
import com.codbex.kronos.engine.hdb.processors.HDBTableFunctionDropProcessor;
import com.codbex.kronos.utils.CommonsUtils;
import jakarta.transaction.Transactional;
import org.apache.commons.io.IOUtils;
import org.eclipse.dirigible.commons.config.Configuration;
import org.eclipse.dirigible.components.api.platform.ProblemsFacade;
import org.eclipse.dirigible.database.sql.DatabaseArtifactTypes;
import org.eclipse.dirigible.database.sql.SqlFactory;
import org.eclipse.dirigible.database.sql.dialects.hana.HanaSqlDialect;
import org.eclipse.dirigible.database.sql.dialects.postgres.PostgresSqlDialect;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.mockito.*;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.ComponentScan;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

import static org.mockito.Mockito.*;

/**
 * The Class HDBTableFunctionProcessorTest.
 */
@SpringBootTest(classes = {HDBTableFunctionCreateProcessor.class, HDBTableFunctionDropProcessor.class})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ComponentScan(basePackages = {"org.eclipse.dirigible.components", "org.eclipse.dirigible.engine.java", "com.codbex.kronos"})
@EntityScan(value = {"org.eclipse.dirigible.components", "com.codbex.kronos"})
@Transactional
@Disabled
public class HDBTableFunctionProcessorTest {

    /** The mock connection. */
    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private Connection mockConnection;

    /** The mock sql factory. */
    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private SqlFactory mockSqlFactory;

    /** The mock statement. */
    @Mock
    private PreparedStatement mockStatement;

    /**
     * Open mocks.
     */
    @BeforeEach
    public void openMocks() {
        MockitoAnnotations.openMocks(this);
    }

    /**
     * Execute create table function if do not exist.
     *
     * @throws IOException Signals that an I/O exception has occurred.
     * @throws SQLException the SQL exception
     */
    @Test
    public void executeCreateTableFunctionIfDoNotExist() throws IOException, SQLException {
        executeCreateTableFunctionSuccessfully(false, 1);
    }

    /**
     * Execute create table function if already exist.
     *
     * @throws IOException Signals that an I/O exception has occurred.
     * @throws SQLException the SQL exception
     */
    @Test
    public void executeCreateTableFunctionIfAlreadyExist() throws IOException, SQLException {
        executeCreateTableFunctionSuccessfully(true, 0);
    }

    /**
     * Execute create table function successfully.
     *
     * @param doExist the do exist
     * @param expectedTimesOfInvocation the expected times of invocation
     * @throws IOException Signals that an I/O exception has occurred.
     * @throws SQLException the SQL exception
     */
    public void executeCreateTableFunctionSuccessfully(boolean doExist, int expectedTimesOfInvocation) throws IOException, SQLException {
        try (MockedStatic<SqlFactory> sqlFactory = Mockito.mockStatic(SqlFactory.class);
                MockedStatic<Configuration> configuration = Mockito.mockStatic(Configuration.class)) {
            sqlFactory.when(() -> SqlFactory.getNative(mockConnection))
                      .thenReturn(mockSqlFactory);
            sqlFactory.when(() -> SqlFactory.deriveDialect(mockConnection))
                      .thenReturn(new HanaSqlDialect());

            HDBTableFunctionCreateProcessor processorSpy = spy(HDBTableFunctionCreateProcessor.class);
            String hdbTableFunctionSample = IOUtils.toString(HDBTableFunctionProcessorTest.class.getResourceAsStream(
                    "/registry/public/tablefunction/OrderTableFunction.hdbtablefunction"), StandardCharsets.UTF_8);

            HDBDataStructureModelBuilder builder = new HDBDataStructureModelBuilder().withContent(hdbTableFunctionSample)
                                                                                     .withType("HDBTABLEFUNCTION")
                                                                                     .withName("\"MYSCHEMA\".\"hdb_view::FUNCTION_NAME\"")
                                                                                     .withSchema("MYSCHEMA");

            HDBTableFunction model = new HDBTableFunction(builder);
            String sql = Constants.HDBTABLEFUNCTION_CREATE + model.getContent();
            sqlFactory.when(() -> SqlFactory.getNative(mockConnection)
                                            .exists(mockConnection, "MYSCHEMA",
                                                    CommonsUtils.extractArtifactNameWhenSchemaIsProvided(model.getName())[1],
                                                    DatabaseArtifactTypes.FUNCTION))
                      .thenReturn(doExist);

            when(mockConnection.prepareStatement(sql)).thenReturn(mockStatement);
            processorSpy.execute(mockConnection, model);

            verify(processorSpy, times(expectedTimesOfInvocation)).executeSql(sql, mockConnection);
        }
    }

    /**
     * Execute create table function postgres SQL failed.
     *
     * @throws Exception the exception
     */
    @Test
    public void executeCreateTableFunctionPostgresSQLFailed() throws Exception {
        IllegalStateException exception = Assertions.assertThrows(IllegalStateException.class, () -> {
            HDBTableFunctionCreateProcessor processorSpy = spy(HDBTableFunctionCreateProcessor.class);

            HDBDataStructureModelBuilder builder = new HDBDataStructureModelBuilder().withName("\"MYSCHEMA\".\"hdb_view::FUNCTION_NAME\"")
                                                                                     .withType("HDBTABLEFUNCTION");
            HDBTableFunction model = new HDBTableFunction(builder);

            try (MockedStatic<SqlFactory> sqlFactory = Mockito.mockStatic(SqlFactory.class);
                    MockedStatic<ProblemsFacade> problemsFacade = Mockito.mockStatic(ProblemsFacade.class)) {
                sqlFactory.when(() -> SqlFactory.getNative(mockConnection))
                          .thenReturn(mockSqlFactory);
                sqlFactory.when(() -> SqlFactory.deriveDialect(mockConnection))
                          .thenReturn(new PostgresSqlDialect());
                // problemsFacade.when(() -> ProblemsFacade.save(any(), any(), any(), any(), any(), any(), any(),
                // any(), any(), any()))
                // .thenAnswer((Answer<Void>) invocation -> null);

                processorSpy.execute(mockConnection, model);
            }
        });
    }

    /**
     * Execute drop table function if do not exist.
     *
     * @throws IOException Signals that an I/O exception has occurred.
     * @throws SQLException the SQL exception
     */
    @Test
    public void executeDropTableFunctionIfDoNotExist() throws IOException, SQLException {
        executeDropTableFunctionSuccessfully(false, 0);
    }

    /**
     * Execute drop table function if already exist.
     *
     * @throws IOException Signals that an I/O exception has occurred.
     * @throws SQLException the SQL exception
     */
    @Test
    public void executeDropTableFunctionIfAlreadyExist() throws IOException, SQLException {
        executeDropTableFunctionSuccessfully(true, 1);
    }

    /**
     * Execute drop table function successfully.
     *
     * @param doExist the do exist
     * @param expectedTimesOfInvocation the expected times of invocation
     * @throws SQLException the SQL exception
     */
    public void executeDropTableFunctionSuccessfully(boolean doExist, int expectedTimesOfInvocation) throws SQLException {
        try (MockedStatic<SqlFactory> sqlFactory = Mockito.mockStatic(SqlFactory.class);
                MockedStatic<Configuration> configuration = Mockito.mockStatic(Configuration.class)) {
            sqlFactory.when(() -> SqlFactory.getNative(mockConnection))
                      .thenReturn(mockSqlFactory);
            sqlFactory.when(() -> SqlFactory.deriveDialect(mockConnection))
                      .thenReturn(new HanaSqlDialect());

            HDBTableFunctionDropProcessor processorSpy = spy(HDBTableFunctionDropProcessor.class);

            HDBDataStructureModelBuilder builder = new HDBDataStructureModelBuilder().withName("\"MYSCHEMA\".\"hdb_view::FUNCTION_NAME\"")
                                                                                     .withType("HDBTABLEFUNCTION");
            HDBTableFunction model = new HDBTableFunction(builder);
            String sql = Constants.HDBTABLEFUNCTION_DROP + model.getName();
            sqlFactory.when(() -> SqlFactory.getNative(mockConnection)
                                            .exists(mockConnection, "MYSCHEMA",
                                                    CommonsUtils.extractArtifactNameWhenSchemaIsProvided(model.getName())[1],
                                                    DatabaseArtifactTypes.FUNCTION))
                      .thenReturn(doExist);

            when(mockConnection.prepareStatement(sql)).thenReturn(mockStatement);
            processorSpy.execute(mockConnection, model);

            verify(processorSpy, times(expectedTimesOfInvocation)).executeSql(sql, mockConnection);
        }
    }

    // @Test // (expected = IllegalStateException.class)
    // public void executeDropTableFunctionFailed() throws Exception {
    // HDBTableFunctionDropProcessor processorSpy = spy(HDBTableFunctionDropProcessor.class);
    //
    // HDBDataStructureModelBuilder builder = new HDBDataStructureModelBuilder()
    // .withName("\"MYSCHEMA\".\"hdb_view::FUNCTION_NAME\"")
    // .withType("HDBTABLEFUNCTION");
    // HDBTableFunction model = new HDBTableFunction(builder);
    //
    // try (MockedStatic<SqlFactory> sqlFactory = Mockito.mockStatic(SqlFactory.class);
    // MockedStatic<ProblemsFacade> problemsFacade = Mockito.mockStatic(ProblemsFacade.class)) {
    // sqlFactory.when(() -> SqlFactory.getNative(mockConnection)).thenReturn(mockSqlFactory);
    // sqlFactory.when(() -> SqlFactory.deriveDialect(mockConnection)).thenReturn(new
    // PostgresSqlDialect());
    // sqlFactory.when(() -> SqlFactory.getNative(mockConnection)
    // .exists(mockConnection, "MYSCHEMA",
    // CommonsUtils.extractArtifactNameWhenSchemaIsProvided(model.getName())[1],
    // DatabaseArtifactTypes.FUNCTION)).thenReturn(true);
    // problemsFacade.when(() -> ProblemsFacade.save(any(), any(), any(), any(), any(), any(), any(),
    // any(), any(), any()))
    // .thenAnswer((Answer<Void>) invocation -> null);
    //
    // processorSpy.execute(mockConnection, model);
    // }
    // }
}
