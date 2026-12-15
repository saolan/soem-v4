package com.saolan.soem.configuracion.dto;

import java.util.List;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ComboTextoDTO;

/**
 * Listas de seleccion de la pantalla de documentos, en una sola respuesta
 * ({@code GET /documentos/catalogos}). Las tablas de DIMM se fijan en el
 * servidor, como en {@code /formas-pago/combo-sri}: el cliente no elige
 * {@code tablaRefe}. Las listas de DIMM traen solo registros activos; un
 * valor guardado que ya no aparezca es un codigo desactivado despues.
 *
 * @param modulos                {@code moduloId}: parametros {@code Parametro-Modulos} activos (valor = id)
 * @param tiposComprobante       {@code dimmId} de egreso e ingreso: DIMM de {@code Tabla4} (valor = id)
 * @param codigosComprobante     {@code tipoComp} y {@code codigoTipoCompRete}: codigos de {@code Tabla4}
 * @param ambientes              {@code ambien}: codigos de {@code DocuElecT2}
 * @param tiposEmision           {@code tipoEmis}: codigos de {@code DocuElecT1}
 * @param documentosElectronicos {@code documeElec}: lista fija
 * @param tiposRetencion         {@code tipoRete}: lista fija
 * @param tiposMovimiento        {@code tipo} de los movimientos: lista fija
 */
public record CatalogosDocumentoDTO(
        List<ComboDTO> modulos,
        List<ComboDTO> tiposComprobante,
        List<ComboTextoDTO> codigosComprobante,
        List<ComboTextoDTO> ambientes,
        List<ComboTextoDTO> tiposEmision,
        List<ComboTextoDTO> documentosElectronicos,
        List<ComboTextoDTO> tiposRetencion,
        List<ComboTextoDTO> tiposMovimiento) {
}
