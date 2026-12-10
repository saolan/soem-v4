package com.saolan.soem.configuracion.servicio;

import java.util.List;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.configuracion.repositorio.DimmRepositorio;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Casos de uso de solo lectura de {@code DIMM}. Por ahora solo el combo por
 * tabla de referencia; el CRUD completo de DIMM queda pendiente.
 */
@ApplicationScoped
public class DimmServicio {

    @Inject
    private DimmRepositorio dimmRepositorio;

    public List<ComboDTO> combo(String tablaRefe) {
        return dimmRepositorio.buscarCombo(tablaRefe.strip());
    }
}
