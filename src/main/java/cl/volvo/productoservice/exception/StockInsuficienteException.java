package cl.volvo.productoservice.exception;

public class StockInsuficienteException extends RuntimeException {
    public StockInsuficienteException(String producto, int disponible, int pedido) {

        super("STOCK INSUFICIENTE PARA " + producto.toUpperCase() + ": QUEDAN " + disponible + " Y SE PIDIERON " + pedido);
    }
}
