package com.miguel.gastos.controller;

import com.miguel.gastos.data.DriverFactory;
import com.miguel.gastos.data.GastoRepository;
import com.miguel.gastos.data.GastoRepositoryFactory;
import com.miguel.gastos.data.ResultadoImportacion;
import com.miguel.gastos.model.*;
import com.miguel.gastos.respaldo.FormatoRespaldo;
import com.miguel.gastos.respaldo.FormatoRespaldoException;
import com.miguel.gastos.respaldo.RespaldoService;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.net.URL;
import java.util.List;
import java.util.ResourceBundle;

public class MainController implements Initializable {

    // Conexión con los fx:id del FXML
    @FXML private Label lblTotal;
    @FXML private Label lblFijos;
    @FXML private Label lblVariables;
    @FXML private Label lblOcio;
    @FXML private TableView<Gasto> tablaGastos;
    @FXML private TableColumn<Gasto, String> colTipo;
    @FXML private TableColumn<Gasto, String> colDescripcion;
    @FXML private TableColumn<Gasto, Double> colMonto;
    @FXML private TableColumn<Gasto, String> colFecha;
    @FXML private TableColumn<Gasto, String> colDetalle;
    @FXML private Label lblRutaDb;

    private final GastoRepository repository = GastoRepositoryFactory.get();
    private final RespaldoService respaldoService = new RespaldoService();
    private ObservableList<Gasto> listaGastos;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        configurarColumnas();
        cargarGastos();
        String rutaDb = DriverFactory.rutaBaseDatos().getAbsolutePath();
        lblRutaDb.setText("BD: " + rutaDb);
        lblRutaDb.setTooltip(new Tooltip(rutaDb));
        tablaGastos.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2) {
                Gasto seleccionado = tablaGastos.getSelectionModel().getSelectedItem();
                if (seleccionado != null) {
                    abrirFormularioEditar(seleccionado);
                }
            }
        });
    }

    private void configurarColumnas() {
        colTipo.setCellValueFactory(data ->
                new SimpleStringProperty(
                        data.getValue().getTipoGasto()));

        colTipo.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String tipo, boolean empty) {
                super.updateItem(tipo, empty);
                if (empty || tipo == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(tipo);
                    String color = switch (tipo.toUpperCase()) {
                        case "FIJO"     -> "#89b4fa";
                        case "VARIABLE" -> "#a6e3a1";
                        case "OCIO"     -> "#fab387";
                        default         -> "#cdd6f4";
                    };
                    setStyle("-fx-text-fill: " + color + "; -fx-font-weight: bold;");
                }
            }
        });

        colDescripcion.setCellValueFactory(
                new PropertyValueFactory<>("descripcion"));

        colMonto.setCellValueFactory(new PropertyValueFactory<>("monto"));
        colMonto.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Double monto, boolean empty) {
                super.updateItem(monto, empty);
                if (empty || monto == null) {
                    setText(null);
                } else {
                    setText(String.format("$%.2f", monto));
                }
            }
        });

        colFecha.setCellValueFactory(data ->
                new SimpleStringProperty(
                        data.getValue().getFecha().toString()));

        // Columna detalle: muestra el atributo extra según el tipo
        colDetalle.setCellValueFactory(data -> {
            Gasto g = data.getValue();
            String detalle = switch (g) {
                case GastoFijo gf       -> "Día de pago: " + gf.getDiaPago();
                case GastoVariable gv   -> gv.getSubcategoria();
                case GastoOcio go       -> go.getEsRecurrente() ? "Recurrente" : "Única vez";
                default                 -> "";
            };
            return new SimpleStringProperty(detalle);
        });
    }

    private void cargarGastos() {
        List<Gasto> gastos = repository.listarTodos();
        listaGastos = FXCollections.observableArrayList(gastos);
        tablaGastos.setItems(listaGastos);
        actualizarTarjetas();
    }

    private void actualizarTarjetas() {
        double total     = listaGastos.stream().mapToDouble(Gasto::getMonto).sum();
        double fijos     = listaGastos.stream().filter(g -> g instanceof GastoFijo)
                .mapToDouble(Gasto::getMonto).sum();
        double variables = listaGastos.stream().filter(g -> g instanceof GastoVariable)
                .mapToDouble(Gasto::getMonto).sum();
        double ocio      = listaGastos.stream().filter(g -> g instanceof GastoOcio)
                .mapToDouble(Gasto::getMonto).sum();

        lblTotal.setText(String.format("$%.2f", total));
        lblFijos.setText(String.format("$%.2f", fijos));
        lblVariables.setText(String.format("$%.2f", variables));
        lblOcio.setText(String.format("$%.2f", ocio));
    }

    @FXML
    private void abrirFormularioNuevo() {
        try {
            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("/fxml/FormularioGasto.fxml"));
            Parent root = loader.load();

            Stage stage = new Stage();
            stage.setTitle("Nuevo Gasto");
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setScene(new Scene(root));
            stage.showAndWait();

            // Al cerrar el formulario, recargamos la tabla
            cargarGastos();

        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void abrirFormularioEditar(Gasto gasto) {
        try {
            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("/fxml/FormularioGasto.fxml"));
            Parent root = loader.load();

            // Pasar el gasto al controlador del formulario
            FormularioController controller = loader.getController();
            controller.cargarGasto(gasto);

            Stage stage = new Stage();
            stage.setTitle("Editar Gasto");
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setScene(new Scene(root));
            stage.showAndWait();

            cargarGastos();

        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    @FXML
    private void eliminarGasto() {
        Gasto seleccionado = tablaGastos.getSelectionModel().getSelectedItem();

        if (seleccionado == null) {
            mostrarAlerta("Selecciona un gasto de la tabla primero.");
            return;
        }

        Alert confirmacion = new Alert(Alert.AlertType.CONFIRMATION,
                "¿Eliminar \"" + seleccionado.getDescripcion() + "\"?",
                ButtonType.YES, ButtonType.NO);
        confirmacion.setHeaderText(null);
        confirmacion.showAndWait().ifPresent(respuesta -> {
            if (respuesta == ButtonType.YES) {
                repository.eliminar(seleccionado.getId());
                cargarGastos();
            }
        });
    }

    private void mostrarAlerta(String mensaje) {
        Alert alert = new Alert(Alert.AlertType.WARNING, mensaje, ButtonType.OK);
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    @FXML
    private void abrirReportes() {
        try {
            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("/fxml/ReportesView.fxml"));
            Parent root = loader.load();

            Stage stage = new Stage();
            stage.setTitle("Reportes");
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setScene(new Scene(root));
            stage.show();

        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    // ===================== Respaldo (exportar/importar) =====================

    @FXML
    private void exportarJson() {
        exportar(FormatoRespaldo.JSON);
    }

    @FXML
    private void exportarCsv() {
        exportar(FormatoRespaldo.CSV);
    }

    private void exportar(FormatoRespaldo formato) {
        String ext = formato.getExtension();
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Exportar gastos (" + formato.name() + ")");
        chooser.setInitialFileName("gastos_" + LocalDate.now() + "." + ext);
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(formato.name(), "*." + ext));

        File archivo = chooser.showSaveDialog(ventana());
        if (archivo == null) return;

        try {
            List<Gasto> gastos = repository.listarTodos();
            Files.writeString(archivo.toPath(),
                    respaldoService.exportar(gastos, formato), StandardCharsets.UTF_8);
            mostrarInfo("Exportados " + gastos.size() + " gasto(s) a:\n" + archivo.getAbsolutePath());
        } catch (IOException e) {
            mostrarError("No se pudo exportar: " + e.getMessage());
        }
    }

    @FXML
    private void importarRespaldo() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Importar gastos");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Respaldo (JSON, CSV)", "*.json", "*.csv"),
                new FileChooser.ExtensionFilter("Todos los archivos", "*.*"));

        File archivo = chooser.showOpenDialog(ventana());
        if (archivo == null) return;

        try {
            String texto = Files.readString(archivo.toPath(), StandardCharsets.UTF_8);
            List<Gasto> gastos = respaldoService.importar(texto);
            ResultadoImportacion resultado = repository.importar(gastos);
            cargarGastos();
            mostrarInfo("Importados " + resultado.getImportados() + " gasto(s).\n"
                    + resultado.getOmitidos() + " duplicado(s) omitido(s).");
        } catch (FormatoRespaldoException e) {
            mostrarError("El archivo no es un respaldo válido.\n" + e.getMessage());
        } catch (IOException e) {
            mostrarError("No se pudo leer el archivo: " + e.getMessage());
        } catch (RuntimeException e) {
            mostrarError("Error al importar: " + e.getMessage());
        }
    }

    private Stage ventana() {
        return (Stage) tablaGastos.getScene().getWindow();
    }

    private void mostrarInfo(String mensaje) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION, mensaje, ButtonType.OK);
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    private void mostrarError(String mensaje) {
        Alert alert = new Alert(Alert.AlertType.ERROR, mensaje, ButtonType.OK);
        alert.setHeaderText(null);
        alert.showAndWait();
    }
}
